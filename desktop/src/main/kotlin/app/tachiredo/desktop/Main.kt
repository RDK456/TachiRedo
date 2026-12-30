@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)

package app.tachiredo.desktop

import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import org.koitharu.kotatsu.parsers.model.MangaPage
import androidx.compose.material.icons.rounded.ImportContacts
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import androidx.compose.material.icons.rounded.ArrowDropDown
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
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.window.WindowPlacement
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
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.MarkEmailUnread
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.AssistChip
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Slider
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SystemUpdateAlt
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
import androidx.compose.material3.LocalContentColor
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.ClearAll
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
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import coil3.ImageLoader
import okio.Path.Companion.toOkioPath
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.ImageRequest
import coil3.request.maxBitmapSize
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
    data object Discover : Page
    data object Settings : Page
    data object Doctor : Page
    data object Duplicates : Page
    data object Log : Page
    data object Downloads : Page
    data object Extras : Page
    data class Details(val entry: Entry) : Page
    data class Reader(val entry: Entry, val chapters: List<MangaChapter>, val index: Int) : Page
}

fun main(args: Array<String>) {
    Crash.watch()
    // Made now: first made by another thread while a screen is being drawn, reading it closes the app
    Options.scale
    // A sign-in page sends the browser to a tachiyomi:// address: Windows starts this app with it. A copy already running takes it.
    args.firstOrNull()?.takeIf { it.startsWith("tachiyomi://") }?.let { link ->
        if (Links.send(link)) return
        Links.startedWith = link
    }
    // A look at one source without a window: --check MANGADEX
    if (args.firstOrNull() == "--check") return check(args.getOrElse(1) { "MANGADEX" })
    // How much of the newest release this folder would need: --delta FOLDER
    if (args.firstOrNull() == "--delta") return runBlocking {
        Updater.chooseBeta(true)
        Updater.check()
        println(Updater.status)
        val release = Updater.available ?: Release("v0.0.14", "https://github.com/RDK456/TachiRedo/releases/download/v0.0.1-beta.7/TachiRedo-v0.0.1-beta.7-windows.zip", 0)
        val size = Sources.httpClient.newCall(okhttp3.Request.Builder().url(release.zipUrl).head().build()).execute().use { it.header("Content-Length")?.toLong() ?: 0 }
        val zip = WebBytes(release.zipUrl, size)
        val (changed, removed) = ZipDelta.plan(ZipDelta.entries(zip), File(args[1]))
        println("zip $size bytes; changed ${changed.map { it.name }}; removed $removed; fetched ${zip.taken} bytes for the table")
        changed.firstOrNull()?.let { ZipDelta.extract(zip, it, File(System.getProperty("java.io.tmpdir"), "delta-test/${it.name.substringAfterLast('/')}")); println("fetched ${zip.taken} bytes in all") }
    }
    application {
        val store = remember { Store() }
        LaunchedEffect(Unit) { withContext(Dispatchers.IO) { runCatching { TimeMachine.save() } } }
        LaunchedEffect(Unit) { AutoSync.run(store) }
        LaunchedEffect(Unit) { HomeServer.startIfOn(store) }
        // Titles from phone-only sources move onto the server's once it has the same extension
        LaunchedEffect(Suwayomi.sources.size) {
            val moved = Suwayomi.adopt(store.entries)
            if (moved != store.entries) store.replace(moved)
        }
        LaunchedEffect(Unit) { Links.listen(); Links.startedWith?.let(Links::handle) }
        // Extensions that the library's phone-only titles need are installed when the engine is up, and again when a pull brings a new source
        val phoneSources = store.entries.filter { it.source.startsWith(PHONE_ONLY) }.mapTo(HashSet()) { it.source }
        LaunchedEffect(Engine.state, phoneSources, Options["autoext", "on"]) {
            if (Options["autoext", "on"] == "on" && Engine.state == Engine.State.RUNNING && phoneSources.isNotEmpty()) {
                try {
                    Suwayomi.loadSources()
                    val m = Suwayomi.missingExtensions(store.entries)
                    if (m.isNotEmpty()) Suwayomi.installMissing(m.keys)
                    val moved = Suwayomi.adopt(store.entries)
                    if (moved != store.entries) store.replace(moved)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.add("Extensions", "Could not install missing extensions", e.message.orEmpty())
                }
            }
        }
        // Covers of titles on extension sources are taken from the engine, which fetches them the way the extension does
        val coverless = store.entries.filter { Suwayomi.needsCover(it) }.mapTo(HashSet()) { it.key }
        LaunchedEffect(Engine.state, Suwayomi.sources.size, coverless) {
            if (Engine.state == Engine.State.RUNNING) Suwayomi.fixCovers(store)
        }
        // Extensions: the engine starts with the app once it has been set up
        LaunchedEffect(Unit) { if (Engine.state == Engine.State.STOPPED) Engine.start() }
        LaunchedEffect(Unit) { AutoBackup.run(store) }
        LaunchedEffect(Unit) { Lock.watch() }
        val stack = remember { mutableStateListOf<Page>(Page.Home) }
        fun back() {
            if (stack.size > 1) stack.removeAt(stack.lastIndex)
        }
        val windowState = rememberWindowState(size = DpSize(1280.dp, 840.dp))
        val startedOn = remember { Display.monitor }
        var askExit by remember { mutableStateOf(false) }
        fun toggleFullscreen() {
            windowState.placement = if (windowState.placement == WindowPlacement.Maximized) WindowPlacement.Floating else WindowPlacement.Maximized
        }
        Window(
            onCloseRequest = { if (Options["confirm_exit", "off"] == "on") askExit = true else exitApplication() },
            title = "TachiRedo",
            icon = androidx.compose.ui.res.painterResource("icon.png"),
            state = windowState,
            onKeyEvent = {
                Lock.touch()
                when {
                    // F11 maximises the window and back; the window stays an ordinary one (taskbar, Alt+Tab), never exclusive full screen
                    Lock.open && shortcut(it) { target -> stack.clear(); if (target is Page.Details) stack.add(Page.Library); stack.add(target) } -> true
                    it.key == Key.F11 && it.type == KeyEventType.KeyUp -> { toggleFullscreen(); true }
                    it.key == Key.Escape && it.type == KeyEventType.KeyUp -> { if (stack.lastOrNull() == Page.Settings && SettingsNav.pop()) true else { back(); true } }
                    else -> false
                }
            },
        ) {
            SingletonImageLoader.setSafe { context ->
                ImageLoader.Builder(context)
                    .components { add(OkHttpNetworkFetcherFactory(callFactory = { Sources.httpClient })) }
                    // Covers are kept on disk: the next visit shows them at once instead of downloading again
                    .diskCache {
                        // "covers" kept AVIF pictures that could not be drawn; the new folder starts clean and the old one is removed
                        runCatching { java.io.File(Store.dataDir(), "covers").deleteRecursively() }
                        coil3.disk.DiskCache.Builder().directory(java.io.File(Store.dataDir(), "covers2").toOkioPath()).maxSizeBytes(400L * 1024 * 1024).build()
                    }
                    .build()
            }
            // A window narrower than this cannot hold the rail and a page side by side
            LaunchedEffect(Unit) { window.minimumSize = java.awt.Dimension(500, 620) }
            // Opens on the chosen monitor, then maximises it (never exclusive full screen) unless the user turned that off
            LaunchedEffect(Unit) {
                Display.origin(startedOn)?.let { (x, y) -> window.setLocation(x, y) }
                if (Display.startFullscreen) {
                    delay(400)
                    windowState.placement = WindowPlacement.Maximized
                }
            }
            val density = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(density.density * Options.scale, density.fontScale)) {
            MaterialTheme(colorScheme = Accent.scheme(), typography = typography) {
            if (askExit) androidx.compose.material3.AlertDialog(
                onDismissRequest = { askExit = false },
                title = { androidx.compose.material3.Text("Close TachiRedo?") },
                confirmButton = { androidx.compose.material3.TextButton(onClick = ::exitApplication) { androidx.compose.material3.Text("Close") } },
                dismissButton = { androidx.compose.material3.TextButton(onClick = { askExit = false }) { androidx.compose.material3.Text("Stay") } },
            )
                androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
                    androidx.compose.runtime.CompositionLocalProvider(LocalCompact provides (maxWidth < 1180.dp), LocalPortrait provides (maxHeight > maxWidth)) {
                        Surface(
                            Modifier.fillMaxSize().pointerInput(Unit) {
                                awaitPointerEventScope { while (true) { awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial); Lock.touch() } }
                            },
                        ) { if (Lock.open) App(store, stack, ::back) { toggleFullscreen() } else LockScreen() }
                    }
                }
            }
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

/** Names a page for the transition and its saved state: two pages on screen at once must never share one. */
internal fun pageKey(page: Page): String = when (page) {
    is Page.Details -> "details ${page.entry.key}"
    is Page.Reader -> "reader ${page.entry.key}"
    else -> page.toString()
}

@Composable
internal fun App(store: Store, stack: MutableList<Page>, back: () -> Unit, fullscreen: () -> Unit) {
    val saved = rememberSaveableStateHolder()
    val page = stack.last()
    CrashNotice()
    Overlays(store) { target -> stack.clear(); if (target is Page.Details) stack.add(Page.Library); stack.add(target) }
    val mending = rememberCoroutineScope()
    val mend: (Entry) -> Unit = remember(store) { { entry -> mending.launch(Dispatchers.IO) { Doctor.mendCover(store, entry) } } }
    androidx.compose.runtime.CompositionLocalProvider(LocalStore provides store, LocalMendCover provides mend) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (page !is Page.Reader && !(page == Page.Home && Accent.paper)) {
            TopBar(page, { target ->
                stack.clear()
                stack.add(target)
            }, fullscreen)
        }
        SharedTransitionLayout(Modifier.weight(1f).fillMaxWidth()) {
            AnimatedContent(
                targetState = page,
                transitionSpec = {
                    (fadeIn(tween(250)) + slideInHorizontally(spring(Spring.DampingRatioLowBouncy)) { it / 12 }) togetherWith
                        fadeOut(tween(150))
                },
                label = "page",
                contentKey = ::pageKey,
            ) { shown ->
                val open: (Entry) -> Unit = { stack.add(Page.Details(it)) }
                saved.SaveableStateProvider(pageKey(shown)) {
                    // Every page sits in one centred column, so that the content never hugs the left on a big screen;
                    // list pages are narrower, like Settings, and the reader keeps the whole width
                    val width = when (shown) {
                        is Page.Reader -> Dp.Unspecified
                        Page.Updates, Page.History, Page.Downloads, Page.Extras, Page.Doctor, Page.Duplicates, Page.Log, Page.Settings -> 980.dp
                        else -> 1560.dp
                    }
                    PaperFrame(shown, store, open) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    Box(if (width == Dp.Unspecified) Modifier.fillMaxSize() else Modifier.widthIn(max = width).fillMaxSize()) {
                    when (shown) {
                        Page.Home -> HomePage(store, this@AnimatedContent, { target -> stack.clear(); stack.add(target) }, open, fullscreen)
                        Page.Browse -> BrowsePage(store, this@AnimatedContent, open)
                        Page.Library -> LibraryPage(store, this@AnimatedContent, stack, open)
                        Page.Updates -> UpdatesPage(store, open)
                        Page.History -> HistoryPage(store, open)
                        Page.Explore -> ExplorePage(store, this@AnimatedContent, open)
                        Page.Discover -> DiscoverPage(open)
                        Page.Settings -> SettingsPage(store) { stack.add(it) }
                        Page.Doctor -> DoctorPage(store, stack)
                        Page.Duplicates -> DuplicatesPage(store)
                        Page.Log -> LogPage()
                        Page.Downloads -> DownloadsPage(store)
                        Page.Extras -> ExtrasPage(store) { stack.add(Page.Details(it)) }
                        is Page.Details -> DetailsPage(store, shown.entry, this@AnimatedContent, back) { chapters, index ->
                            stack.add(Page.Reader(shown.entry, chapters, index))
                        }
                        is Page.Reader -> MaterialTheme(colorScheme = Accent.scheme(reading = true), typography = typography) { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { ReaderPage(store, shown, back) { stack[stack.lastIndex] = shown.copy(index = it) } } }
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

/** A cover that lifts under the mouse, and glides into the details page. */
@Composable
private fun SharedTransitionScope.Cover(
    entry: Entry,
    visibility: AnimatedVisibilityScope,
    modifier: Modifier = Modifier,
    index: Int = 0,
    title: Boolean = true,
    badge: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val scale by animateFloatAsState(
        if (hovered && onClick != null) 1.06f else 1f,
        spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow),
    )
    // Only the first screenful rises in; covers scrolled into view later just appear, which saves work on a big library
    val risen = remember { Animatable(if (index >= 18) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (index >= 18) return@LaunchedEffect
        delay((index % 12) * 40L)
        risen.animateTo(1f, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessLow))
    }
    CoverMenu(entry, onClick) {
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
        val mend = LocalMendCover.current
        Picture(entry.cover, entry.source, Modifier.fillMaxSize(), onDead = { mend(entry) })
        if (badge != null) {
            Text(
                badge,
                color = MaterialTheme.colorScheme.onPrimary,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp)).padding(horizontal = 4.dp, vertical = 1.dp),
            )
        }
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
}

@Composable
/** [small] decodes the picture tiny: for backdrops, stretching a few pixels looks blurred and costs far less than a blur filter. */
internal fun Picture(url: String?, source: String, modifier: Modifier, scale: ContentScale = ContentScale.Crop, small: Boolean = false, crisp: Boolean = false, alignment: Alignment = Alignment.Center, onDead: () -> Unit = {}, shape: (Float) -> Unit = {}) {
    val context = LocalPlatformContext.current
    // The extension engine starts after the window: what it was asked too early is asked again
    var attempt by remember(url) { mutableStateOf(0) }
    var failed by remember(url) { mutableStateOf(false) }
    LaunchedEffect(url, failed) {
        if (failed && attempt < 20 && url?.startsWith("http://127.0.0.1") == true) {
            delay(3_000)
            failed = false
            attempt++
        }
    }
    AsyncImage(
        model = remember(url, source, small, attempt) {
            ImageRequest.Builder(context)
                .data(url)
                .memoryCacheKeyExtra("attempt", "$attempt")
                .apply { if (small) size(48, 72) }
                // Pages are decoded whole: a strip decoded to fit the screen first would stay blurry from the cache
                .apply { if (crisp) size(coil3.size.Size.ORIGINAL).maxBitmapSize(coil3.size.Size(4096, 32768)) }
                .httpHeaders(
                    NetworkHeaders.Builder().set(SOURCE_HEADER, source).apply {
                        val site = url?.toHttpUrlOrNull()
                        if (site != null && (source.startsWith(PHONE_ONLY) || source.startsWith(SERVER_SOURCE)) && site.host != "127.0.0.1") set("Referer", "${site.scheme}://${site.host}/")
                    }.build(),
                )
                .build()
        },
        contentDescription = null,
        onError = {
            failed = true
            // The engine's own addresses fail while it starts: those are only given up on after some tries
            if (url?.startsWith("http://127.0.0.1") != true || attempt >= 5) onDead()
        },
        onSuccess = { shape(it.result.image.height.toFloat() / it.result.image.width.coerceAtLeast(1)) },
        contentScale = scale,
        alignment = alignment,
        // Pages the source sent small are stretched with a cubic filter, which keeps edges and letters sharper than the default
        filterQuality = if (crisp) FilterQuality.High else FilterQuality.Low,
        modifier = modifier,
    )
}

/** Runs a source request off the window's thread; the error is shown with a way to try again. */
@Composable
private fun <T> Load(vararg keys: Any?, block: suspend () -> T, failed: @Composable () -> Unit = {}, content: @Composable (T) -> Unit) {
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
            now == null -> Skeleton()
            now.isSuccess -> content(now.getOrThrow())
            else -> Column(
                Modifier.fillMaxSize(),
                Arrangement.Center,
                Alignment.CenterHorizontally,
            ) {
                Text(now.exceptionOrNull()?.message ?: "Could not load", Modifier.widthIn(max = 500.dp))
                Button(onClick = { attempt++ }) { Label("Try again") }
                Box(Modifier.padding(top = 16.dp)) { failed() }
            }
        }
    }
}

@Composable
internal fun Heading(text: String) {
    // Not full width: pages put their buttons in the same row as the heading
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(headingIcon(text), null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
        Text(text, style = MaterialTheme.typography.headlineSmall)
    }
}

@Composable
private fun SharedTransitionScope.HomePage(store: Store, visibility: AnimatedVisibilityScope, go: (Page) -> Unit, open: (Entry) -> Unit, fullscreen: () -> Unit) {
    var message by remember { mutableStateOf<String?>(null) }
    val syncScope = rememberCoroutineScope()
    var syncing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (Updater.available == null && Updater.status.isEmpty()) Updater.check() }
    val reading = Vault.visible(store.entries).filter { it.lastReadAt > HomeClear.at }.sortedByDescending { it.lastReadAt }.take(12)
    val library = Vault.visible(store.entries).filter { it.saved }.sortedBy { it.title.lowercase() }
    val featured = (reading + library).distinctBy { it.key }.take(8)
    val launcherItems = (reading + library).distinctBy { it.key }.take(30)
    var turn by remember { mutableStateOf(0) }
    LaunchedEffect(featured.size) {
        while (featured.size > 1) {
            delay(8_000)
            turn++
        }
    }
    // Recommendations come from the web once per library, in the background, and are kept for the next visit
    val recommended by produceState<List<Entry>?>(null, library.size) { value = withContext(Dispatchers.IO) { Picks.recommended(library) } }
    val trending by produceState<List<Entry>?>(null, library.size) { value = withContext(Dispatchers.IO) { Picks.trending(library) } }
    val catalogue by produceState<DiscoverData?>(null) { value = runCatching { DiscoverRepository.load(refresh = false) }.getOrNull() }
    val last = reading.firstOrNull()
    val similar = last?.let { l -> recommended.orEmpty().filter { it.genres.intersect(l.genres).size >= 2 }.take(16) }.orEmpty()
    val paper = Accent.paper
    fun telegram(pull: Boolean, push: Boolean) {
        if (syncing) return
        syncScope.launch {
            syncing = true
            message = if (pull && !push) "Pulling…" else if (push && !pull) "Pushing…" else "Syncing…"
            message = try { AutoSync.now(store, pull, push) } finally { syncing = false }
        }
    }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
    val screen = maxHeight
    val across = maxWidth
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(if (paper) 16.dp else 28.dp), verticalArrangement = Arrangement.spacedBy(30.dp)) {
        if (paper) item {
            val act = BentoActions(go, open, fullscreen, { message = syncWithPhone(store, false) ?: message }, { telegram(pull = true, push = false) }, { telegram(pull = false, push = true) })
            Bento(featured, library, message, act, Modifier.height((screen - 32.dp).coerceAtMost(across * 0.62f).coerceAtLeast(560.dp)))
        }
        if (!paper) item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Welcome back", style = MaterialTheme.typography.headlineLarge)
                    Text(
                        if (library.isEmpty()) "Sync your phone's library to begin" else "${library.size} titles in your library",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                if (reading.isNotEmpty()) OutlinedButton(onClick = { HomeClear.now() }) { Label("Clear continue reading", Icons.Rounded.ClearAll) }
                OutlinedButton(onClick = { message = syncWithPhone(store, false) ?: message }) { Label("Sync with phone") }
                run {
                    OutlinedButton(enabled = !syncing, onClick = { telegram(pull = true, push = false) }) { Label("Pull", Icons.Rounded.CloudDownload) }
                    OutlinedButton(enabled = !syncing, onClick = { telegram(pull = false, push = true) }) { Label("Push", Icons.Rounded.CloudUpload) }
                    Tip("Pull, then push") { IconButton(enabled = !syncing, onClick = { telegram(pull = true, push = true) }) { Icon(Icons.Rounded.Sync, "Sync both ways") } }
                }
                if (store.syncFile != null) {
                    TextButton(onClick = { message = syncWithPhone(store, true) ?: message }) { Label("Change file") }
                }
            }
        }
        Updater.available?.let { r ->
            item {
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth().clickable { go(Page.Settings) }) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Rounded.SystemUpdateAlt, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text("Update ${r.tag} is ready. Open Settings to install it.", color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
            }
        }
        if (featured.isNotEmpty() && !paper) item { Launcher(launcherItems, open, Modifier.height(if (LocalPortrait.current) 1000.dp else 620.dp)) }
        if (reading.isNotEmpty()) {
            item {
                Shelf(Icons.Rounded.PlayArrow, "Continue reading") {
                    items(reading.take(10), key = { "read" + it.key }) { Box(Modifier.width(150.dp)) { PlainCover(it) { open(it) } } }
                }
            }
        }
        discoverHome(catalogue, go)
        if (similar.isNotEmpty() && last != null) {
            item {
                Shelf(Icons.Rounded.AutoAwesome, "Because you read ${last.title}") {
                    items(similar, key = { "like" + it.key }) { Box(Modifier.width(150.dp)) { PlainCover(it) { open(it) } } }
                }
            }
        }
        item {
            Shelf(Icons.Rounded.Explore, "Recommended for you", action = {
                TextButton(onClick = { go(Page.Explore) }) { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Text("More"); Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(18.dp)) } }
            }) {
                val picks = recommended
                when {
                    picks == null -> item { Row(Modifier.height(120.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { CircularProgressIndicator(Modifier.size(22.dp)); Text("Finding titles for you") } }
                    picks.isEmpty() -> item { Text(if (library.isEmpty()) "Recommendations appear once your library is here." else "Nothing found right now.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    else -> items(picks.take(20), key = { "rec" + it.key }) { Box(Modifier.width(150.dp)) { PlainCover(it) { open(it) } } }
                }
            }
        }
        if (!trending.isNullOrEmpty()) {
            item {
                Shelf(Icons.Rounded.LocalFireDepartment, "Popular now") {
                    items(trending.orEmpty(), key = { "pop" + it.key }) { Box(Modifier.width(150.dp)) { PlainCover(it) { open(it) } } }
                }
            }
        }
        app.tachiredo.shared.Kitsu.KINDS.forEach { kind ->
            item {
                val found by produceState<List<app.tachiredo.shared.Kitsu.Title>>(emptyList(), kind) {
                    value = withContext(Dispatchers.IO) {
                        val genre = library.flatMap { it.genres }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
                        runCatching { app.tachiredo.shared.Kitsu.popular(Sources.httpClient, kind, genre) }.getOrDefault(emptyList())
                    }
                }
                if (found.isNotEmpty()) {
                    Shelf(Icons.Rounded.Explore, "Popular $kind") {
                        items(found, key = { it.cover }) { title ->
                            AsyncImage(
                                title.cover, title.name,
                                Modifier.width(150.dp).height(220.dp).clip(RoundedCornerShape(14.dp)).clickable { Nav.search = title.name; go(Page.Browse) },
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            )
                        }
                    }
                }
            }
        }
        if (library.isNotEmpty()) {
            item {
                Shelf(Icons.Rounded.LibraryBooks, "Your library", action = {
                    TextButton(onClick = { go(Page.Library) }) { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Text("See all"); Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(18.dp)) } }
                }) {
                    items(library.take(16), key = { "lib" + it.key }) { Box(Modifier.width(150.dp)) { PlainCover(it) { open(it) } } }
                }
            }
        }
    }
    }
}

@Composable
internal fun PlainCover(entry: Entry, onClick: () -> Unit) {
    CoverMenu(entry, onClick) {
    Box(Modifier.aspectRatio(2f / 3f).clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick)) {
        val mend = LocalMendCover.current
        Picture(entry.cover, entry.source, Modifier.fillMaxSize(), onDead = { mend(entry) })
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
}

/** One title over a glow of its own colours, changing by itself. */
@Composable
private fun Hero(entry: Entry, open: (Entry) -> Unit) {
    Box(Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(28.dp)).clickable { open(entry) }) {
        Crossfade(entry, animationSpec = tween(900), label = "hero") { shown ->
            Box(Modifier.fillMaxSize()) {
                Picture(shown.cover, shown.source, Modifier.fillMaxSize().graphicsLayer { alpha = 0.55f }, small = true)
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
                        Text(Sources.named(shown.source)?.title ?: Suwayomi.label(shown.source), color = MaterialTheme.colorScheme.primary)
                        if (shown.genres.isNotEmpty()) Text(shown.genres.take(4).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Button(onClick = { open(shown) }) { Label(if (shown.lastReadAt > 0) "Continue reading" else "Start reading") }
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
/** Marks a title that came from a source only the phone has: kept in the library, found again on a PC source by Scan and fix. */
internal const val PHONE_ONLY = "phone:"

internal fun syncWithTelegram(store: Store, pull: Boolean = true, push: Boolean = true): String = runCatching {
    val bytes = Telegram.pull() ?: return@runCatching "Nothing pinned yet: sync once from the phone first."
    applySync(store, bytes, pull, push) { Telegram.push(it) }
}.getOrElse { "Telegram sync failed: ${it.message}" }

/** The phone's number for a source as this app names it: a built-in one, or an extension's whether installed here or not. */
internal fun phoneSourceId(name: String): Long? = Sources.named(name)?.let { sourceId(it.name) }
    ?: name.removePrefix(PHONE_ONLY).removePrefix(SERVER_SOURCE).toLongOrNull().takeIf { name.startsWith(PHONE_ONLY) || name.startsWith(SERVER_SOURCE) }

/**
 * Takes the phone's data in ([pull]) and passes [save] the new file when this app changed anything in it ([push]).
 * Pull alone changes only this app; push alone sends this app's changes and takes nothing in.
 */
internal fun applySync(store: Store, bytes: ByteArray, pull: Boolean = true, push: Boolean = true, save: (ByteArray) -> Unit): String {
    // Discover saves and feeds travel with the library
    val theirs = runCatching { discoverIn(bytes) }.getOrNull()
    if (pull && theirs != null) DiscoverStore.decode(theirs)?.let { other ->
        val own = DiscoverStore.library
        DiscoverStore.set(DiscoverLibrary((own.saved + other.saved).distinct(), (own.feeds + other.feeds).distinctBy { it.name }, (own.hidden + other.hidden).distinct(), other.segments + own.segments))
    }
    val discoverJson = kotlinx.serialization.json.Json.encodeToString(DiscoverLibrary.serializer(), DiscoverStore.library)
    val save: (ByteArray) -> Unit = { out -> save(if (push && DiscoverStore.library != DiscoverLibrary()) withDiscover(out, discoverJson) else out) }
    val byId = Sources.byPhoneId
    val before = store.entries.count { it.saved }
    val (all, skipped) = if (pull) importBackup(bytes, store.entries) { byId[it]?.name ?: Suwayomi.nameFor(it) } else store.entries to 0
    if (pull) store.replace(Suwayomi.adopt(all))
    val (out, changed) = if (!push) bytes to 0 else writeBack(bytes, all, ::phoneSourceId, System.currentTimeMillis() / 1000)
    if (changed > 0) save(out)
    // What was marked unread here has reached the file; the mark is not kept, or it would block a later read on the phone
    if (push && all.any { it.unread.isNotEmpty() || it.unmarked.isNotEmpty() || it.removed }) store.replace(all.map { if (it.unread.isEmpty() && it.unmarked.isEmpty() && !it.removed) it else it.copy(unread = emptySet(), unmarked = emptySet(), removed = false) })
    // The file now says what was just written, and that is what the next sync compares against
    if (pull && push && changed > 0) store.replace(importBackup(out, store.entries) { byId[it]?.name ?: Suwayomi.nameFor(it) }.first)
    if (!push) return "The file holds $lastFileFavorites library titles. Pulled: ${all.count { it.saved } - before} new here, ${all.count { it.saved }} in all" +
        if (skipped > 0) ", skipped $skipped from sources this app lacks" else ""
    if (!pull) return if (changed == 0) "Nothing to push: the phone already has your changes" else "Pushed $changed changes to the phone"
    return "The file holds $lastFileFavorites library titles. Synced: ${all.count { it.saved } - before} new here, ${all.count { it.saved }} in all, $changed updated on the phone" +
        if (skipped > 0) ", skipped $skipped from sources this app lacks" else ""
}

@Composable
private fun SharedTransitionScope.BrowsePage(store: Store, visibility: AnimatedVisibilityScope, open: (Entry) -> Unit) {
    var sourceName by rememberSaved("")
    var text by rememberSaved("")
    var query by rememberSaved("")
    val source = Sources.named(sourceName)
    val server = Suwayomi.source(sourceName)
    var extensions by remember { mutableStateOf(false) }
    if (extensions) {
        ExtensionsPanel(store) { extensions = false }
        return
    }
    LaunchedEffect(Unit) { if (Suwayomi.sources.isEmpty()) runCatching { Suwayomi.loadSources() } }
    if (source == null && server == null) {
        Column(Modifier.fillMaxSize().padding(28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            var english by remember { mutableStateOf(Options["english_only", "on"] == "on") }
            var adult by remember { mutableStateOf(Options["show_adult", "off"] == "on") }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Heading("Sources")
                Box(Modifier.weight(1f))
                OutlinedButton(onClick = { extensions = true }) { Icon(Icons.Rounded.Extension, null, Modifier.size(18.dp)); Label("Extensions") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(text, { text = it }, placeholder = { Text("Find a source") }, singleLine = true)
                FilterChip(english, { english = !english }, { Text("English only") })
                FilterChip(adult, { adult = !adult; Options.set("show_adult", if (adult) "on" else "off") }, { Text("Show 18+") })
            }
            val asked = remember(Nav.search) { Nav.search.orEmpty() }
            androidx.compose.runtime.key(asked) { GlobalSearch(open, english, adult, asked) }
            val shown = Sources.all.filter {
                (!english || it.locale == "en") &&
                    (adult || it.contentType != ContentType.HENTAI) &&
                    it.title.contains(text, ignoreCase = true)
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                // An installed extension is shown whatever its language, so none goes missing
                items(Suwayomi.sources.filter { (adult || !it.nsfw) && it.name.contains(text, ignoreCase = true) }, key = { "sw" + it.id }) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        onClick = { sourceName = SERVER_SOURCE + it.id; text = ""; query = "" },
                    ) { Text("${it.name} · extension (${it.lang})", Modifier.padding(14.dp)) }
                }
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
                    ) { Text(it.title + SourceHealth.label(it.name), Modifier.padding(14.dp)) }
                }
            }
        }
        return
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { sourceName = "" }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Sources") }
            Heading(source?.title ?: server!!.name)
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                text, { text = it }, placeholder = { Text("Search this source") }, singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                modifier = Modifier.weight(1f).onPreviewKeyEvent {
                    if (it.key == Key.Enter && it.type == KeyEventType.KeyDown) { query = text.trim(); true } else false
                },
            )
            Button(onClick = { query = text.trim() }) { Icon(Icons.Filled.Search, null, Modifier.padding(end = 6.dp)); Text("Search") }
        }
        var latest by remember(sourceName) { mutableStateOf(false) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!latest, { latest = false }, { Text("Popular") }, leadingIcon = { Icon(Icons.Rounded.LocalFireDepartment, null, Modifier.size(18.dp)) })
            FilterChip(latest, { latest = true }, { Text("Latest") }, leadingIcon = { Icon(Icons.Rounded.NewReleases, null, Modifier.size(18.dp)) })
        }
        Load(sourceName, query, latest, block = {
            if (source == null) return@Load Suwayomi.list(sourceName, latest, query)
            val parser = Sources.parser(source)
            val orders = parser.availableSortOrders
            val wanted = if (query.isNotEmpty()) SortOrder.RELEVANCE else if (latest) SortOrder.UPDATED else SortOrder.POPULARITY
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
                val owned = if (Options["hide_in_library", "off"] == "on") store.entries.filter { it.saved }.map { it.key }.toSet() else emptySet()
                itemsIndexed(found.distinctBy { it.url }.filter { it.toEntry().key !in owned && !hiddenAsAdult(sourceName, it.tags.map { t -> t.title }) }, key = { _, it -> it.url }) { index, manga ->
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

internal suspend fun details(entry: Entry): Manga = try {
    loadDetails(entry).also { SourceHealth.record(entry.source, true) }
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    if (!entry.source.startsWith(PHONE_ONLY)) SourceHealth.record(entry.source, false)
    throw e
}

private suspend fun loadDetails(entry: Entry): Manga {
    if (Suwayomi.isServerSource(entry.source)) return Suwayomi.details(entry)
    val source = Sources.named(entry.source)
        ?: error("This title comes from a source only your phone has. Press Install this source, or use Scan and fix on the Library page to find the title on another source.")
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
        Picture(current.cover, current.source, Modifier.fillMaxWidth().height(360.dp).graphicsLayer { alpha = 0.35f }, small = true)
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
                if (current.source.startsWith(PHONE_ONLY)) InstallSourceButton(store, current, back)
                Button(
                    onClick = { store.put(current.copy(saved = !current.saved, removed = current.saved)) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (current.saved) "In library" else "Add to library") }
                EntryDoctor(store, current)
                allTrackers.filter { it.signedIn }.forEach { tracker ->
                    var searching by remember { mutableStateOf(false) }
                    OutlinedButton(onClick = { searching = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (tracker.name in current.tracked) "Tracked on ${tracker.name}" else "Track on ${tracker.name}")
                    }
                    current.tracked[tracker.name]?.let { id -> if (tracker.canEdit) TrackEdit(tracker, id, current) }
                    if (searching) {
                        TrackDialog(tracker, current, { searching = false }) {
                            store.put(current.copy(tracked = current.tracked + (tracker.name to it)))
                            Log.add("Tracked", current.title, "linked on ${tracker.name}")
                        }
                    }
                }
            }
            Box(Modifier.weight(1f).fillMaxHeight()) {
                Load(entry.key, block = { details(entry) }, failed = { Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) { BrowserCheckButton(current.source); SourceDown(store, current, back) } }) { manga: Manga ->
                    // One language or group at a time, the one with the most chapters first
                    val branches = remember(manga) { inReadingOrder(manga.chapters.orEmpty()) }
                    // The unread number on the cover counts against what the source has now
                    LaunchedEffect(manga) { store.counted(entry, branches.firstOrNull()?.second?.size ?: 0) }
                    var branch by remember(manga) { mutableStateOf(0) }
                    var extra by remember(manga, branch) { mutableStateOf(emptyList<MangaChapter>()) }
                    // Remembered for each title
                    val oneEach = Options["one_${entry.key}", "0"] == "1"
                    val chapters = branches.getOrNull(branch)?.second.orEmpty().let { own ->
                        remember(own, extra, oneEach) {
                            val all = if (extra.isEmpty()) own else (own + extra).sortedBy { it.number }
                            if (oneEach) mixGroups(all, branches) else all
                        }
                    }
                    val next = chapters.indexOfFirst { it.url !in current.read }
                    val newestFirst = rememberSaved("1")
                    var onlyUnread by remember { mutableStateOf(false) }
                    var more by remember { mutableStateOf(false) }
                    val shown = chapters.let { if (newestFirst.value == "1") it.asReversed() else it }
                        .filter { !onlyUnread || it.url !in current.read }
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
                                if (manga.tags.isNotEmpty()) {
                                    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        items(manga.tags.map { it.title }.take(12)) {
                                            AssistChip(onClick = {}, label = { Text(it) })
                                        }
                                    }
                                }
                                Text(
                                    manga.description.orEmpty().replace(Regex("<[^>]+>"), " ").trim(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = if (more) Int.MAX_VALUE else 5,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.clickable { more = !more },
                                )
                                OutlinedTextField(
                                    current.notes, { store.put(store.get(entry).copy(notes = it)) },
                                    label = { Text("My notes") }, leadingIcon = { Icon(Icons.Rounded.EditNote, null) },
                                    modifier = Modifier.fillMaxWidth(), minLines = 1, maxLines = 4,
                                )
                                LaunchedEffect(chapters) {
                                    val link = Nav.link?.takeIf { it.title.equals(current.title, ignoreCase = true) } ?: return@LaunchedEffect
                                    val i = chapters.indexOfFirst { it.number == link.chapter }
                                    if (i < 0) return@LaunchedEffect
                                    Nav.link = null
                                    store.put(store.get(current).copy(lastChapter = chapters[i].url, page = link.page))
                                    read(chapters, i)
                                }
                                FillGaps(store, current, chapters) { extra = it }
                                if (oneEach || branches.size > 1 || withoutDuplicates(chapters).size < chapters.size) {
                                    FilterChip(oneEach, { Options.set("one_${entry.key}", if (oneEach) "0" else "1") }, { Text("One of each chapter, mixing groups") })
                                }
                                WelcomeBack(current, chapters) { read(chapters, it) }
                                if (next >= 0) {
                                    Button(onClick = { read(chapters, next) }) {
                                        Text(if (current.read.isEmpty()) "Start reading" else "Continue")
                                    }
                                }
                                val scope = rememberCoroutineScope()
                                OutlinedButton(onClick = {
                                    scope.launch { chapters.filter { it.url !in current.read }.forEach { runCatching { Downloads.save(current, it) } } }
                                }) { Label("Download unread") }
                                if (chapters.any { it.url in current.read && Downloads.has(current, it) }) DeleteReadDownloads(current, chapters)
                                if (branches.size > 1) {
                                    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        itemsIndexed(branches) { index, it ->
                                            FilterChip(index == branch, { branch = index }, { Text(it.first ?: "Default") })
                                        }
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Heading("${chapters.size} chapters")
                                    Box(Modifier.weight(1f))
                                    FilterChip(onlyUnread, { onlyUnread = !onlyUnread }, { Text("Unread") }, leadingIcon = { Icon(Icons.Rounded.MarkEmailUnread, null, Modifier.size(18.dp)) })
                                    Tip(if (newestFirst.value == "1") "Newest first" else "Oldest first") {
                                        IconButton(onClick = { newestFirst.value = if (newestFirst.value == "1") "0" else "1" }) {
                                            Icon(Icons.Rounded.SwapVert, "Order")
                                        }
                                    }
                                    Tip("Mark all read") {
                                        IconButton(onClick = { store.put(store.get(entry).let { it.copy(read = it.read + chapters.map { c -> c.url }) }) }) { Icon(Icons.Rounded.DoneAll, "Mark all read") }
                                    }
                                    Tip("Open the title's page in the browser") {
                                        IconButton(onClick = { runCatching { java.awt.Desktop.getDesktop().browse(java.net.URI(manga.publicUrl)) } }) { Icon(Icons.Rounded.OpenInBrowser, "Open in browser") }
                                    }
                                }
                            }
                        }
                        items(shown, key = { it.url }) { chapter ->
                            val scope = rememberCoroutineScope()
                            val isRead = chapter.url in current.read
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                onClick = { read(chapters, chapters.indexOf(chapter)) },
                            ) {
                                Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    remember(chapter.url, Downloads.busy[chapter.url]) { runCatching { Downloads.files(current, chapter)?.firstOrNull() }.getOrNull() }?.let {
                                        Picture(it, current.source, Modifier.padding(end = 12.dp).size(width = 38.dp, height = 52.dp).clip(RoundedCornerShape(6.dp)))
                                    }
                                    Text(
                                        chapter.name(),
                                        Modifier.weight(1f).padding(vertical = 12.dp),
                                        color = if (isRead) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f) else Color.Unspecified,
                                    )
                                    val progress = Downloads.busy[chapter.url]
                                    when {
                                        progress != null -> Text(progress, style = MaterialTheme.typography.bodySmall)
                                        Downloads.has(current, chapter) -> Tip("Saved on this PC") { Icon(Icons.Rounded.DownloadDone, "Saved", tint = MaterialTheme.colorScheme.primary) }
                                        else -> Tip("Save for offline") { IconButton(onClick = { scope.launch { runCatching { Downloads.save(current, chapter) } } }) { Icon(Icons.Rounded.Download, "Save") } }
                                    }
                                    Tip(if (chapter.url in current.bookmarks) "Remove bookmark" else "Bookmark") {
                                        IconButton(onClick = {
                                            val now = store.get(entry)
                                            store.put(if (chapter.url in now.bookmarks) now.copy(bookmarks = now.bookmarks - chapter.url, unmarked = now.unmarked + chapter.url) else now.copy(bookmarks = now.bookmarks + chapter.url, unmarked = now.unmarked - chapter.url))
                                        }) {
                                            if (chapter.url in current.bookmarks) Icon(Icons.Rounded.Bookmark, "Bookmarked", tint = MaterialTheme.colorScheme.primary)
                                            else Icon(Icons.Rounded.BookmarkBorder, "Bookmark")
                                        }
                                    }
                                    Tip(if (isRead) "Mark unread" else "Mark read") {
                                        IconButton(onClick = {
                                            val now = store.get(entry)
                                            store.put(if (chapter.url in now.read) now.copy(read = now.read - chapter.url, unread = now.unread + chapter.url) else now.copy(read = now.read + chapter.url, unread = now.unread - chapter.url))
                                        }) { Icon(if (isRead) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, if (isRead) "Read" else "Unread") }
                                    }
                                    Tip("Mark this and everything before it read") {
                                        IconButton(onClick = {
                                            val now = store.get(entry)
                                            val upTo = chapters.indexOf(chapter)
                                            store.put(now.copy(read = now.read + chapters.take(upTo + 1).map { it.url }))
                                        }) { Icon(Icons.Rounded.VerticalAlignTop, "Mark above read") }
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

private suspend fun pagesOf(chapter: MangaChapter) =
    if (Suwayomi.isServerSource(chapter.source.name)) Suwayomi.pages(chapter) else Sources.parser(Sources.named(chapter.source.name)!!).getPages(chapter)

/** The next chapter's page list, asked for while the end of this one is read. */
private object Prefetch {
    private var url: String? = null
    private var pages: List<org.koitharu.kotatsu.parsers.model.MangaPage>? = null

    suspend fun load(chapterUrl: String, fetch: suspend () -> List<org.koitharu.kotatsu.parsers.model.MangaPage>) {
        if (url == chapterUrl) return
        url = chapterUrl
        pages = null
        val found = withContext(Dispatchers.IO) { runCatching { fetch() }.getOrNull() }
        if (url == chapterUrl) pages = found
    }

    fun take(chapterUrl: String) = pages?.takeIf { url == chapterUrl && it.isNotEmpty() }.also {
        if (url == chapterUrl) { url = null; pages = null }
    }
}

private fun MangaChapter.name() = title?.takeIf { it.isNotBlank() } ?: "Chapter " + numberString().orEmpty()

/** Pages one under the other, which suits webtoons and reads fine for the rest. */
@Composable
private fun ReaderPage(store: Store, page: Page.Reader, back: () -> Unit, goTo: (Int) -> Unit) {
    val chapter = page.chapters[page.index]
    androidx.compose.runtime.DisposableEffect(page.entry.key) {
        Reading.series = page.entry.key
        onDispose { Reading.series = null }
    }
    // "Skip read chapters": the next one is the next unread chapter
    fun nextIndex(): Int {
        val read = store.get(page.entry).read
        if (Options["skip_read", "off"] != "on") return page.index + 1
        return (page.index + 1..page.chapters.lastIndex).firstOrNull { page.chapters[it].url !in read } ?: page.index + 1
    }
    val hasNext = page.index < page.chapters.lastIndex
    val hideBar = Options["reader_fullscreen", "off"] == "on"
    // Incognito for the whole app, or only for 18+ sources when that is chosen in Settings
    val incognito = Reading.incognito || (Options["incognito_adult", "off"] == "on" && Sources.named(page.entry.source)?.contentType == ContentType.HENTAI)
    val tools = remember { ReaderTools() }
    var continuous by remember { mutableStateOf(Options["continuous", "on"] == "on") }
    var bookFill by remember { mutableStateOf(Options["book_fill", "off"] == "on") }
    Column(Modifier.fillMaxSize().background(Options.readerBackground)) {
        if (!hideBar) Row(
            Modifier.fillMaxWidth().padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            Text("${page.entry.title} · ${chapter.name()}", Modifier.weight(1f), maxLines = 1)
            val paged = Reading.mode != ReadingMode.WEBTOON
            if (paged) {
                Tip("Book mode: two facing pages (D)") {
                IconButton(onClick = tools::book) { Icon(Icons.Rounded.ImportContacts, "Book mode", tint = if (tools.double) MaterialTheme.colorScheme.primary else LocalContentColor.current) }
                }
                if (tools.double) Tip(if (bookFill) "Filling the width: scroll for the rest" else "Whole pages on screen") {
                    IconButton(onClick = { bookFill = !bookFill; Options.set("book_fill", if (bookFill) "on" else "off") }) {
                        Icon(Icons.Rounded.OpenInFull, "Fill the screen", tint = if (bookFill) MaterialTheme.colorScheme.primary else LocalContentColor.current)
                    }
                }
            } else {
                Tip(if (continuous) "Continuous: the next chapter follows on" else "One chapter at a time") {
                    IconButton(onClick = { continuous = !continuous; Options.set("continuous", if (continuous) "on" else "off") }) {
                        Icon(Icons.Rounded.AllInclusive, "Continuous chapters", tint = if (continuous) MaterialTheme.colorScheme.primary else LocalContentColor.current)
                    }
                }
                Tip("Book mode: two facing pages") {
                    IconButton(onClick = { Reading.mode = ReadingMode.LEFT_TO_RIGHT; if (!tools.double) tools.book() }) { Icon(Icons.Rounded.ImportContacts, "Book mode") }
                }
            }
            Tip("Reading mode: ${Reading.mode.label}") {
                IconButton(onClick = { Reading.mode = Reading.mode.next() }) { Icon(Reading.mode.icon, Reading.mode.label) }
            }
            Tip("Narrower") { IconButton(onClick = { Reading.width = (Reading.width - 100).coerceAtLeast(400) }) { Icon(Icons.Rounded.ZoomOut, "Narrower") } }
            Tip("Wider") { IconButton(onClick = { Reading.width = (Reading.width + 100).coerceAtMost(1600) }) { Icon(Icons.Rounded.ZoomIn, "Wider") } }
            OutlinedButton(onClick = { goTo(page.index - 1) }, enabled = page.index > 0) { Label("Previous") }
            OutlinedButton(onClick = { goTo(nextIndex()) }, enabled = hasNext) { Label("Next") }
        }
        if (isText(page.entry.source)) NovelChapter(store, page, chapter, incognito, if (hasNext) ({ goTo(nextIndex()) }) else null)
        else if (continuous && Reading.mode == ReadingMode.WEBTOON) ContinuousStrip(store, page, incognito, goTo)
        else Load(chapter.url, block = {
            val saved = Downloads.files(page.entry, chapter)
            saved to if (saved != null) emptyList() else Prefetch.take(chapter.url) ?: pagesOf(chapter)
        }) { (saved, pages) ->
            val count = saved?.size ?: pages.size
            LaunchedEffect(chapter.url) {
                if (incognito) return@LaunchedEffect
                val current = store.get(page.entry)
                store.put(current.copy(lastChapter = chapter.url, lastReadAt = System.currentTimeMillis(), page = if (current.lastChapter == chapter.url) current.page else 0))
                AutoSync.kick()
            }
            val resume = remember(chapter.url) { store.get(page.entry).let { if (it.lastChapter == chapter.url) it.page.coerceIn(0, (count - 1).coerceAtLeast(0)) else 0 } }
            val list = androidx.compose.runtime.key(chapter.url) { rememberLazyListState(resume) }
            var shown by remember(chapter.url) { mutableStateOf(resume) }
            val paged = Reading.mode != ReadingMode.WEBTOON
            val at = if (paged) shown else list.firstVisibleItemIndex
            LaunchedEffect(chapter.url, at) {
                if (incognito) return@LaunchedEffect
                delay(1_500)
                val current = store.get(page.entry)
                if (current.lastChapter == chapter.url && current.page != at) {
                    store.put(current.copy(page = at, lastReadAt = System.currentTimeMillis()))
                    AutoSync.kick()
                }
            }
            // Read once the end has been reached: scrolled to, or the last page turned to
            val atEnd = if (paged) (if (tools.double) spread(shown, count).last else shown) >= count - 1 else list.layoutInfo.visibleItemsInfo.lastOrNull()?.index == count
            LaunchedEffect(atEnd) {
                if (atEnd && count > 0 && !incognito) {
                    delay(1_000)
                    finishChapter(store, page.entry, chapter)
                }
            }
            val scope = rememberCoroutineScope()
            val pace = remember { Pace() }
            LaunchedEffect(chapter.url, at) {
                if (count - at > pace.ahead(System.currentTimeMillis())) return@LaunchedEffect
                val next = page.chapters.getOrNull(nextIndex()) ?: return@LaunchedEffect
                if (next.url != chapter.url && !Downloads.has(page.entry, next)) Prefetch.load(next.url) { pagesOf(next) }
            }
            val source = Sources.named(chapter.source.name)
            @Composable
            fun pictureUrl(n: Int): String? {
                val mangaPage = pages.getOrNull(n)
                val url by produceState(saved?.get(n), mangaPage) {
                    if (mangaPage != null) {
                        value = if (source == null) mangaPage.url else withContext(Dispatchers.IO) { runCatching { Sources.parser(source).getPageUrl(mangaPage) }.getOrNull() }
                    }
                }
                return url
            }
            val offer = @Composable {
                if (!incognito) OtherDeviceBar(store.get(page.entry), chapter.url, at, count) { n ->
                    if (paged) shown = n else scope.launch { list.scrollToItem(n) }
                }
            }
            if (paged && count > 0) {
                val focus = remember { FocusRequester() }
                LaunchedEffect(chapter.url, tools.asking, tools.text, tools.pages, tools.quote) { if (!tools.asking && !tools.text && !tools.pages && !tools.quote) focus.requestFocus() }
                val rtl = Reading.mode == ReadingMode.RIGHT_TO_LEFT
                GoToPage(tools, count, { shown }) { shown = it }
                tools.copyLink = {
                    val link = ReadLink(page.entry.title, chapter.number, shown).text()
                    runCatching { java.awt.Toolkit.getDefaultToolkit().systemClipboard.setContents(java.awt.datatransfer.StringSelection(link), null) }
                }
                if (tools.text) PageText(pictureUrl(shown), page.entry, chapter.source.name) { tools.text = false }
                if (tools.quote) QuoteCard(pictureUrl(shown), chapter.source.name, page.entry.title) { tools.quote = false }
                val here = pictureUrl(shown)
                // Webtoon strips would be a thin line fitted to the screen: they are shown full width and scrolled
                val strips = remember(chapter.url) { androidx.compose.runtime.mutableStateMapOf<Int, Boolean>() }
                var cameFrom by remember(chapter.url) { mutableStateOf(shown) }
                tools.markAd = { if (here != null) scope.launch { tools.notice = AdPages.mark(here, chapter.source.name) } }
                LaunchedEffect(here) {
                    val before = cameFrom
                    cameFrom = shown
                    // Only a page reached by turning to it is stepped over
                    val turn = shown - before
                    if (here == null || turn == 0 || kotlin.math.abs(turn) > 2 || shown + turn !in 0 until count) return@LaunchedEffect
                    if (AdPages.isAd(here, chapter.source.name)) shown += if (turn > 0) 1 else -1
                }
                LaunchedEffect(here, Music.on) { Music.page(here, chapter.source.name) }
                androidx.compose.runtime.DisposableEffect(Unit) { onDispose { Music.stop() } }
                if (tools.notice.isNotEmpty()) {
                    LaunchedEffect(tools.notice) { delay(2_500); tools.notice = "" }
                    Text(tools.notice, Modifier.padding(8.dp), style = MaterialTheme.typography.bodySmall)
                }
                if (tools.pages) PageStrip(count, shown, chapter.source.name, { pictureUrl(it) }, { shown = it }) { tools.pages = false }
                val step = { turn: Int ->
                    val now = if (tools.double) spread(shown, count) else shown..shown
                    val target = if (turn > 0) now.last + 1 else if (tools.double) spread(now.first - 1, count).first else shown - 1
                    // At the last page, forward goes on to the next chapter when asked to
                    if (turn > 0 && now.last >= count - 1 && hasNext && Options["auto_next", "off"] == "on") goTo(nextIndex())
                    else if (turn < 0 && now.first == 0 && page.index > 0 && Options["auto_next", "off"] == "on") goTo(page.index - 1)
                    else shown = target.coerceIn(0, count - 1)
                }
                // The next picture is asked for while this one is read
                if (shown + 1 < count) pictureUrl(shown + 1).let { }
                Box(
                    Modifier.fillMaxSize().focusRequester(focus).focusable().onKeyEvent {
                        if (tools.key(it) { back -> shown = back }) return@onKeyEvent true
                        if (it.type != KeyEventType.KeyDown) return@onKeyEvent false
                        when (it.key) {
                            Key.DirectionRight -> { step(if (rtl) -1 else 1); true }
                            Key.DirectionLeft -> { step(if (rtl) 1 else -1); true }
                            Key.Spacebar, Key.PageDown -> { step(1); true }
                            Key.PageUp -> { step(-1); true }
                            Key.Escape -> { back(); true }
                            else -> false
                        }
                    },
                ) {
                    Box(Modifier.align(Alignment.TopCenter).zIndex(1f)) { offer() }
                    if (tools.bubbles) Box(Modifier.fillMaxSize().zIndex(2f)) { BubbleZoom(pictureUrl(shown), chapter.source.name) { tools.bubbles = false } }
                    if (tools.inPlace) Box(Modifier.fillMaxSize().zIndex(2f)) { InPlaceTranslation(pictureUrl(shown), page.entry, chapter.source.name) { tools.inPlace = false } }
                    if (tools.versions) Box(Modifier.fillMaxSize().zIndex(2f)) { OtherVersion(store.entries, page.entry, chapter, pictureUrl(shown), shown) { tools.versions = false } }
                    // The page turns like a leaf of a book: it swings off the spine over the next one
                    val leaf = Options["page_turn", "on"] == "on"
                    var forward by remember(chapter.url) { mutableStateOf(true) }
                    AnimatedContent(
                        shown,
                        Modifier.fillMaxSize(),
                        transitionSpec = {
                            forward = targetState > initialState
                            if (leaf) {
                                (EnterTransition.None togetherWith ExitTransition.KeepUntilTransitionsFinished).apply { targetContentZIndex = if (forward) -1f else 1f }
                            } else {
                                fadeIn(tween(320)) togetherWith fadeOut(tween(320))
                            }
                        },
                        label = "leaf",
                    ) { n ->
                        val turn by transition.animateFloat({ tween(450) }, "turn") {
                            when (it) {
                                androidx.compose.animation.EnterExitState.PreEnter -> if (forward) 0f else 1f
                                androidx.compose.animation.EnterExitState.Visible -> 0f
                                androidx.compose.animation.EnterExitState.PostExit -> if (forward) 1f else 0f
                            }
                        }
                        Box(
                            Modifier.fillMaxSize().graphicsLayer {
                                if (leaf) {
                                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(if (rtl) 1f else 0f, 0.5f)
                                    rotationY = turn * if (rtl) 90f else -90f
                                    cameraDistance = 16f * density
                                }
                            }.background(Options.readerBackground),
                        ) {
                            if (tools.double && bookFill && spread(n, count).let { it.first < it.last }) Row(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).sharpened()) {
                                val pair = spread(n, count).toList().let { if (rtl) it.reversed() else it }
                                // The click layer would swallow the mouse wheel, so each page turns on its own side
                                pair.forEachIndexed { side, it ->
                                    Box(Modifier.weight(1f).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { step(if ((side == 0) != (rtl != (Options["tap_invert", "off"] == "on"))) -1 else 1) }) {
                                        Picture(pictureUrl(it), page.entry.source, Modifier.fillMaxWidth().heightIn(min = 300.dp), ContentScale.FillWidth, crisp = true)
                                    }
                                }
                            } else if (tools.double) Row(Modifier.fillMaxSize().sharpened().magnifier(tools.magnify)) {
                                val pair = spread(n, count).toList().let { if (rtl) it.reversed() else it }
                                pair.forEachIndexed { side, it ->
                                    val toSpine = if (pair.size < 2) Alignment.Center else if (side == 0) Alignment.CenterEnd else Alignment.CenterStart
                                    Picture(pictureUrl(it), page.entry.source, Modifier.weight(1f).fillMaxHeight(), ContentScale.Fit, crisp = true, alignment = toSpine)
                                }
                            } else if (strips[n] == true) Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
                                Picture(pictureUrl(n), page.entry.source, Modifier.widthIn(max = Reading.width.dp).fillMaxWidth().sharpened(), ContentScale.FillWidth, crisp = true)
                            } else Picture(pictureUrl(n), page.entry.source, Modifier.fillMaxSize().widthIn(max = Reading.width.dp).align(Alignment.Center).sharpened().magnifier(tools.magnify), if (Options["fit", "screen"] == "width") ContentScale.FillWidth else ContentScale.Fit, crisp = true) { if (it > 3f) strips[n] = true }
                        }
                    }
                    // Not over a strip: the layer would swallow the mouse wheel. Arrow keys still turn
                    if (if (tools.double) !(bookFill && spread(shown, count).let { it.first < it.last }) else strips[shown] != true) Row(Modifier.fillMaxSize()) {
                        Box(Modifier.weight(1f).fillMaxHeight().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { step(if (rtl != (Options["tap_invert", "off"] == "on")) 1 else -1) })
                        Box(Modifier.weight(1f).fillMaxHeight().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { step(if (rtl != (Options["tap_invert", "off"] == "on")) -1 else 1) })
                    }
                    tools.from?.let { back ->
                        OutlinedButton(onClick = { tools.from = null; shown = back }, Modifier.align(Alignment.TopCenter).padding(10.dp)) { Text("Back to page ${back + 1}") }
                    }
                    val facing = if (tools.double) spread(shown, count) else shown..shown
                    if (Options.pageCount) Text((if (facing.first == facing.last) "${shown + 1}" else "${facing.first + 1}–${facing.last + 1}") + " / $count", Modifier.align(Alignment.BottomCenter).padding(10.dp).clickable { tools.asking = true }.background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 4.dp), style = MaterialTheme.typography.labelLarge)
                }
            } else {
            AutoScrolled(page.entry, chapter.url, list) {
            LazyColumn(Modifier.fillMaxSize().sharpened(), state = list, horizontalAlignment = Alignment.CenterHorizontally) {
                items(count) { n ->
                    Picture(
                        pictureUrl(n),
                        page.entry.source,
                        Modifier.widthIn(max = Reading.width.dp).fillMaxWidth().heightIn(min = 300.dp).padding(horizontal = (Options["side_padding", "0"].toIntOrNull() ?: 0).dp),
                        ContentScale.FillWidth,
                        crisp = true,
                    )
                }
                item {
                    Button(
                        onClick = { goTo(nextIndex()) },
                        enabled = hasNext,
                        modifier = Modifier.padding(24.dp),
                    ) { Label("Next chapter") }
                }
            }
            Box(Modifier.align(Alignment.TopCenter)) { offer() }
            }
            }
        }
    }
}

@Composable
private fun SharedTransitionScope.LibraryPage(store: Store, visibility: AnimatedVisibilityScope, stack: MutableList<Page>, open: (Entry) -> Unit) {
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<String?>(Options["start_category", ""].ifBlank { null }) }
    // The parents of "Action/Isekai" get a tab of their own too
    val names = store.entries.filter { it.saved }.flatMap { it.categories }
        .flatMap { name -> name.split('/').runningReduce { path, part -> "$path/$part" } }.distinct().sorted()
    var options by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<Set<String>?>(null) }
    val seed = remember { kotlin.random.Random.nextInt() }
    val everything = Vault.visible(store.entries).filter { it.saved }
    val library = LibraryView.apply(everything, query, category, seed)
    if (options) LibraryOptionsDialog { options = false }
    Column(Modifier.fillMaxSize().padding(28.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Wraps onto more lines when the window is narrow, so the search box never gets squeezed to a sliver
        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
        androidx.compose.foundation.layout.FlowRow(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Heading("Library")
            Text(if (library.size == 1) "1 title" else "${library.size} titles", style = MaterialTheme.typography.bodyMedium)
            Tip("Filter, sort and display") {
                IconButton(onClick = { options = true }) {
                    Icon(Icons.Rounded.FilterList, "Filter, sort and display", tint = if (LibraryView.filtering) MaterialTheme.colorScheme.primary else LocalContentColor.current)
                }
            }
            Tip("Select several titles") {
                IconButton(onClick = { picked = if (picked == null) emptySet() else null }) {
                    Icon(if (picked == null) Icons.Rounded.Checklist else Icons.Rounded.Close, "Select")
                }
            }
            OutlinedButton(onClick = { stack.add(Page.Doctor) }) { Label("Scan and fix") }
            OutlinedTextField(query, { query = it }, singleLine = true, placeholder = { Text("Search library") }, leadingIcon = { Icon(Icons.Filled.Search, null) }, shape = RoundedCornerShape(24.dp), modifier = Modifier.widthIn(min = 240.dp, max = 320.dp))
        }
        // Titles no source here can serve: ones only the phone has, and ones whose dropped extension no longer works
        val dead by produceState(emptySet<String>(), Suwayomi.sources.size) { value = runCatching { Suwayomi.deadSources(store.entries) }.getOrDefault(emptySet()) }
        val stuck = library.filter { it.source.startsWith(PHONE_ONLY) || it.source in dead }
        stuck.size.takeIf { it > 0 }?.let { n ->
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Rounded.Info, null)
                    Text("$n titles have a source that is missing or not working here. Scan and fix finds them on other sources.", Modifier.weight(1f))
                    EngineSetUp()
                    Button(onClick = {
                        Doctor.only = stuck.mapTo(HashSet()) { it.key }
                        stack.add(Page.Doctor)
                    }) { Label("Scan and fix") }
                }
            }
        }
        // Category tabs, as on the phone: the first is everything, then one per category with its number of titles
        if (names.isNotEmpty()) {
            val tabs = listOf<String?>(null) + names
            fun label(c: String?) = (c ?: "All") + if (LibraryView.tabCounts) " (${everything.count { c == null || LibraryView.inCategory(it.categories, c) }})" else ""
            androidx.compose.material3.ScrollableTabRow(selectedTabIndex = tabs.indexOf(category).coerceAtLeast(0), edgePadding = 0.dp, divider = {}) {
                tabs.forEach { c -> androidx.compose.material3.Tab(category == c, { category = c }, text = { Text(label(c)) }) }
            }
        }
        picked?.let { now ->
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${now.size} selected", Modifier.weight(1f), color = MaterialTheme.colorScheme.onPrimaryContainer)
                    TextButton(onClick = { picked = library.map { it.key }.toSet() }) { Label("Select all", Icons.Rounded.SelectAll) }
                    TextButton(enabled = now.isNotEmpty(), onClick = {
                        store.replace(store.entries.map { if (it.key in now) it.copy(saved = false, removed = true) else it })
                        picked = null
                    }) { Label("Remove from library", Icons.Rounded.Delete) }
                }
            }
        }
        if (library.isEmpty()) {
            Text(
                when {
                    store.entries.none { it.saved } -> "Nothing saved yet. Sync with the phone on Home, or save a title from Browse."
                    else -> "No title matches your search, category or filters."
                },
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(top = 24.dp),
            )
        }
        if (library.isEmpty() && everything.isNotEmpty()) OutlinedButton(onClick = { query = ""; category = null; LibraryView.reset() }) { Text("Show all titles") }
        fun choose(e: Entry) { if (picked == null) open(e) else picked = picked!!.let { now -> if (e.key in now) now - e.key else now + e.key } }
        fun badgeOf(e: Entry) = if (picked?.contains(e.key) == true) "Selected" else e.info?.let { it.chapters - e.read.size }?.takeIf { n -> n > 0 && LibraryView.badge }?.toString()
        if (LibraryView.display == LibDisplay.LIST) {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(library, key = { it.key }) { e ->
                    Row(
                        Modifier.fillMaxWidth().hoverRow().clickable { choose(e) }.padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Picture(e.cover, e.source, Modifier.width(48.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(8.dp)))
                        Text(e.title, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, maxLines = 1)
                        badgeOf(e)?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge) }
                    }
                }
            }
        } else LazyVerticalGrid(
            columns = GridCells.Adaptive(LibraryView.size.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            itemsIndexed(library, key = { _, it -> it.key }) { index, it ->
                when (LibraryView.display) {
                    LibDisplay.COMFORTABLE -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Cover(it, visibility, index = index, title = false, badge = badgeOf(it)) { choose(it) }
                        Text(it.title, maxLines = 2, style = MaterialTheme.typography.bodyMedium)
                    }
                    LibDisplay.COVER -> Cover(it, visibility, index = index, title = false, badge = badgeOf(it)) { choose(it) }
                    else -> Cover(it, visibility, index = index, badge = badgeOf(it)) { choose(it) }
                }
            }
        }
    }
}

@Composable
private fun HistoryPage(store: Store, open: (Entry) -> Unit) {
    val read = Vault.visible(store.entries).filter { it.lastReadAt > 0 }.sortedByDescending { it.lastReadAt }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Heading("History") }
        if (read.isEmpty()) item { Text("Nothing read here yet.") }
        items(read, key = { it.key }) {
            Row(
                Modifier.fillMaxWidth().hoverRow().clickable { open(it) }.padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Picture(it.cover, it.source, Modifier.width(56.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(10.dp)))
                Column(Modifier.weight(1f)) {
                    Text(it.title, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(
                        listOfNotNull(if (it.lastChapter != null && it.page > 0) "Page ${it.page + 1}" else null, ago(it.lastReadAt)).joinToString(" · "),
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
    var coming by remember { mutableStateOf(false) }
    if (coming) ComingUp(store, open) { coming = false }
    // "Update only titles I have started" leaves out the ones with nothing read
    val library = Vault.visible(store.entries).filter { it.saved && (Options["update_started", "off"] != "on" || it.read.isNotEmpty()) }
    // Sources the library uses, then the well-stocked one, are asked for a cover that is missing
    val repairTargets = remember(library.size) {
        (library.groupingBy { it.source }.eachCount().entries.sortedByDescending { it.value }.map { it.key } + "MANGADEX")
            .distinct().filter { Sources.named(it) != null }.take(8)
    }
    var attempt by remember { mutableStateOf(0) }
    var checked by remember { mutableStateOf(0) }
    val found by produceState<List<Triple<Entry, Int, String>>?>(null, attempt) {
        value = null
        checked = 0
        val counter = java.util.concurrent.atomic.AtomicInteger()
        val gate = kotlinx.coroutines.sync.Semaphore(4)
        value = withContext(Dispatchers.IO) {
            library.map { entry ->
                async {
                    gate.withPermit {
                        runCatching {
                            val manga = details(entry)
                            val chapters = inReadingOrder(manga.chapters.orEmpty()).firstOrNull()?.second.orEmpty()
                            val kept = if (Options["repair_covers", "on"] == "on") Doctor.repairCover(store.get(entry), manga, repairTargets) else store.get(entry)
                            if (kept.cover != store.get(entry).cover) store.put(kept)
                            store.counted(entry, chapters.size)
                            val unread = chapters.filter { it.url !in entry.read }
                            // A few at a time per title, so one big backlog does not fill the disk
                            if (Reading.autoDownload) unread.take(Options["auto_count", "3"].toIntOrNull() ?: AUTO_CHAPTERS).forEach { runCatching { Downloads.save(store.get(entry), it) } }
                            unread.takeIf { it.isNotEmpty() }?.let { Triple(entry, it.size, it.last().name()) }
                        }.getOrNull().also { checked = counter.incrementAndGet() }
                    }
                }
            }.awaitAll().filterNotNull().sortedByDescending { it.second }
        }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Heading("Updates"); OutlinedButton(onClick = { coming = true }) { Text("Coming up") }
                Box(Modifier.weight(1f))
                SyncButton(store)
                Button(enabled = found != null, onClick = { attempt++ }) { Label("Update library", Icons.Rounded.Refresh) }
            }
        }
        if (found == null) item {
            val done = if (library.isEmpty()) 0f else checked.toFloat() / library.size
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Updating library… $checked/${library.size} (${(done * 100).toInt()}%)")
                androidx.compose.material3.LinearProgressIndicator(progress = { done }, modifier = Modifier.fillMaxWidth())
            }
        }
        if (found?.isEmpty() == true) item { Text("Nothing new to read.") }
        items(found.orEmpty(), key = { it.first.key }) { (entry, count, newest) ->
            Row(
                Modifier.fillMaxWidth().hoverRow().clickable { open(entry) }.padding(8.dp),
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
    LaunchedEffect(go) {
        hits = runCatching {
            tracker.search(text).ifEmpty {
                // Nothing under this name: the tracker may list the title under another one
                WebCover.aliases(Replacement.names(text, emptyList())).take(6)
                    .firstNotNullOfOrNull { name -> tracker.search(name).ifEmpty { null } }.orEmpty()
            }
        }
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = close,
        confirmButton = { TextButton(onClick = close) { Label("Close") } },
        title = { Text("Track on ${tracker.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(text, { text = it }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = { go++ }) { Label("Search") }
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
internal fun TrackerCard(tracker: Tracker) {
    var a by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val arrived = Links.arrived
    val user by produceState<String?>(null, tracker.signedIn, arrived) {
        value = if (!tracker.signedIn) null else runCatching { tracker.user() }.getOrElse { it.message }
    }
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(tracker.name, style = MaterialTheme.typography.titleLarge)
            if (tracker.signedIn) {
                Text("Signed in: ${user ?: "checking"}")
                OutlinedButton(onClick = { tracker.signOut() }) { Label("Sign out") }
                Text("Open a title, press Track on ${tracker.name}, and what you read here is sent to your list.", style = MaterialTheme.typography.bodySmall)
            } else if (tracker.tokenOnly) {
                Text("Copy your token from the account's API page, then paste it here.", style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = { runCatching { java.awt.Desktop.getDesktop().browse(java.net.URI(tracker.authUrl()!!)) } }) { Label("Open ${tracker.name} API page") }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(a, { a = it }, singleLine = true, placeholder = { Text("Token") }, modifier = Modifier.width(520.dp))
                    Button(onClick = { scope.launch { message = runCatching { tracker.signIn(a) }.exceptionOrNull()?.message; a = "" } }) { Label("Sign in") }
                }
            } else if (tracker.usesPassword) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(a, { a = it }, singleLine = true, placeholder = { Text("User name or email") })
                    OutlinedTextField(
                        b, { b = it }, singleLine = true, placeholder = { Text("Password") },
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    )
                    Button(onClick = {
                        scope.launch { message = runCatching { tracker.signIn(a, b) }.exceptionOrNull()?.message; b = "" }
                    }) { Label("Sign in") }
                }
            } else {
                Text("Allow access in the browser; it comes back here by itself. The browser may ask once to open TachiRedo.", style = MaterialTheme.typography.bodySmall)
                Button(onClick = { message = Links.begin(tracker) }) { Label("Sign in with ${tracker.name}", Icons.AutoMirrored.Rounded.Login) }
            }
            (message ?: Links.message)?.let { Text(it, color = if (it.startsWith("Signed in")) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun SharedTransitionScope.ExplorePage(store: Store, visibility: AnimatedVisibilityScope, open: (Entry) -> Unit) {
    val hide = rememberSaved("")
    var seed by remember { mutableStateOf(kotlin.random.Random.nextInt()) }
    val library = store.entries.filter { it.saved }
    val excluded = hide.value.split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
    val year = rememberSaved("")
    val status = rememberSaved("")
    val state = org.koitharu.kotatsu.parsers.model.MangaState.entries.firstOrNull { it.name == status.value }
    val shelves = remember(library.size, seed, hide.value, year.value, status.value) { exploreShelves(library, seed, excluded, year.value.toIntOrNull(), state) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(28.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
        item {
            @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
            androidx.compose.foundation.layout.FlowRow(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Heading("Explore")
                Text("New picks every time, from the genres in your library", style = MaterialTheme.typography.bodyMedium)
                Box {
                    var menu by remember { mutableStateOf(false) }
                    OutlinedButton(onClick = { menu = true }) { Label(if (excluded.isEmpty()) "Hide genres" else "Hiding ${excluded.size}", Icons.Rounded.ArrowDropDown) }
                    androidx.compose.material3.DropdownMenu(menu, { menu = false }, Modifier.heightIn(max = 420.dp)) {
                        val genres = remember(library.size) { (excluded + taste(library.map { it.genres }, 30).keys + COMMON_GENRES).distinct().sorted() }
                        genres.forEach { genre ->
                            val on = genre in excluded
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(genre.replaceFirstChar { it.uppercase() }) },
                                leadingIcon = { androidx.compose.material3.Checkbox(on, null) },
                                onClick = { hide.value = (if (on) excluded - genre else excluded + genre).joinToString(",") },
                            )
                        }
                    }
                }
                val now = java.time.Year.now().value
                Choice("Year", year.value, listOf("" to "Any") + listOf(now, now - 1, now - 3, now - 5, now - 10).map { "$it" to "$it+" }) { year.value = it }
                Choice("Status", status.value, listOf("" to "Any", "ONGOING" to "Ongoing", "FINISHED" to "Completed", "PAUSED" to "On hiatus", "ABANDONED" to "Cancelled")) { status.value = it }
                OutlinedButton(onClick = { seed = kotlin.random.Random.nextInt() }) { Label("Shuffle", Icons.Rounded.Shuffle) }
            }
        }
        if (library.isEmpty()) item { Text("Sync your library from the phone first (Home, Sync with phone). Until then Explore shows what is new and popular.") }
        items(shelves, key = { it.title + seed }) { shelf ->
            Load(seed, shelf.title, year.value, status.value, block = { shelf.load() }) { found: List<Entry> ->
                var all by androidx.compose.runtime.saveable.rememberSaveable(shelf.title) { mutableStateOf(false) }
                val toggle: @Composable () -> Unit = {
                    androidx.compose.material3.TextButton(onClick = { all = !all }) { Text(if (all) "Show less" else "Show more") }
                }
                if (found.isNotEmpty() && !all) Shelf(shelf.icon, shelf.title, action = toggle) {
                    items(found, key = { shelf.title + it.key }) { Box(Modifier.width(150.dp)) { PlainCover(it) { open(it) } } }
                }
                if (found.isNotEmpty() && all) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Section(shelf.icon, shelf.title, toggle)
                    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) { found.forEach { Box(Modifier.width(150.dp)) { PlainCover(it) { open(it) } } } }
                }
            }
        }
    }
}

@Composable
private fun Choice(name: String, value: String, options: List<Pair<String, String>>, pick: (String) -> Unit) {
    Box {
        var menu by remember { mutableStateOf(false) }
        OutlinedButton(onClick = { menu = true }) {
            Label(if (value.isEmpty()) name else options.firstOrNull { it.first == value }?.second ?: value, Icons.Rounded.ArrowDropDown)
        }
        androidx.compose.material3.DropdownMenu(menu, { menu = false }) {
            options.forEach { (key, label) ->
                androidx.compose.material3.DropdownMenuItem(text = { Text(label) }, onClick = { pick(key); menu = false })
            }
        }
    }
}

@Composable
internal fun UpdateCard(exit: () -> Unit = { kotlin.system.exitProcess(0) }) {
    val scope = rememberCoroutineScope()
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Updates", style = MaterialTheme.typography.titleLarge)
            Text("Version $VERSION", style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterChip(Updater.beta, { Updater.chooseBeta(true) }, { Text("Beta") })
                FilterChip(!Updater.beta, { Updater.chooseBeta(false) }, { Text("Stable") })
                OutlinedButton(enabled = !Updater.busy, onClick = { scope.launch { Updater.check() } }) { Label("Check for updates") }
                Updater.available?.let { r ->
                    Button(enabled = !Updater.busy, onClick = { scope.launch { Updater.install(r, exit) } }) { Label("Update to ${r.tag}") }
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
                if (Log.entries.isNotEmpty()) OutlinedButton(onClick = { Log.clear() }) { Label("Clear") }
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
    }) { Label("Scan and fix this title") }
    var options by remember { mutableStateOf<List<Pair<org.koitharu.kotatsu.parsers.model.Manga, Int>>?>(null) }
    OutlinedButton(enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
        busy = true
        text = "Asking the other sources"
        scope.launch {
            options = Doctor.alternatives(entry, Doctor.targetsFor(store.entries.filter { it.saved }))
            text = if (options.isNullOrEmpty()) "No other source has this title." else "Pick where to move it to."
            busy = false
        }
    }) { Label("Move to another source", Icons.Rounded.SwapVert) }
    options?.forEach { (found, chapters) ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(found.source.name, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text("${found.title} · $chapters chapters", style = MaterialTheme.typography.bodySmall, maxLines = 1)
            }
            Button(enabled = !busy, onClick = {
                busy = true
                text = "Moving…"
                scope.launch {
                    withContext(Dispatchers.IO) { Doctor.migrate(store, entry, found) }
                    options = null
                    text = "Moved to ${found.source.name}. Go back and open it from the Library."
                    busy = false
                }
            }) { Label("Move") }
        }
    }
    text?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    proposal?.let { p ->
        Button(modifier = Modifier.fillMaxWidth(), onClick = {
            proposal = null
            text = "Fixing…"
            scope.launch {
                withContext(Dispatchers.IO) { p.apply(store) }
                text = "Fixed."
            }
        }) { Label("Apply") }
    }
}

@Composable
internal fun TelegramCard() {
    var token by remember { mutableStateOf(Telegram.token) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PairButton()
        Heading("Sync through Telegram")
        Text(
            "Make a bot with @BotFather, paste its token here, and send /start to it. Use the same token on the phone.",
            style = MaterialTheme.typography.bodySmall,
        )
        OutlinedTextField(token, { token = it; Telegram.token = it }, label = { Text("Bot token") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        AutoSyncRow()
        var result by remember { mutableStateOf<String?>(null) }
        val scope = rememberCoroutineScope()
        OutlinedButton(onClick = { scope.launch { result = "Checking"; result = withContext(Dispatchers.IO) { Telegram.diagnose() } } }) { Label("Test Telegram connection", Icons.AutoMirrored.Rounded.Send) }
        result?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}

/** For a title whose source only the phone has: installs that source's extension here, then goes [back] to the list, where the title now opens. */
@Composable
private fun InstallSourceButton(store: Store, entry: Entry, back: () -> Unit) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    Button(
        enabled = !busy,
        modifier = Modifier.fillMaxWidth(),
        onClick = {
            scope.launch {
                busy = true
                message = "Looking for the extension…"
                message = try {
                    if (Suwayomi.url == "http://127.0.0.1:4567" || Suwayomi.url.isEmpty()) Engine.start()
                    if (Engine.state == Engine.State.NOT_SET_UP && Suwayomi.sources.isEmpty()) {
                        "Set up extensions first: Settings, Browse, Extensions."
                    } else {
                        Suwayomi.loadSources()
                        val found = Suwayomi.missingExtensions(listOf(entry))
                        if (found.isNotEmpty()) Suwayomi.installMissing(found.keys)
                        val moved = Suwayomi.adopt(store.entries)
                        if (Suwayomi.adopt(listOf(entry)).single().source != entry.source) {
                            store.replace(moved)
                            back()
                            ""
                        } else if (found.isEmpty()) {
                            "None of your extension repositories has this source."
                        } else {
                            "The extension could not be installed. Try again."
                        }
                    }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    e.message ?: "The extension could not be installed."
                }
                busy = false
            }
        },
    ) { Text(if (busy) "Installing…" else "Install this source") }
    if (message.isNotEmpty()) Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** A chapter read to its end: the mark, the download clean-up and the trackers. */
private suspend fun finishChapter(store: Store, entry: Entry, chapter: MangaChapter) {
    val current = store.get(entry)
    store.put(current.copy(read = current.read + chapter.url))
    if (Options["delete_after_read", "off"] == "on") Downloads.remove(entry, chapter)
    AutoSync.kick()
    if (chapter.number >= 1f && Options["track_auto", "on"] == "on") {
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

/** A scrolling chapter with the auto-scroll keys: A starts and stops, plus and minus change the speed. */
@Composable
private fun AutoScrolled(entry: Entry, restart: Any, list: LazyListState, content: @Composable BoxScope.() -> Unit) {
    val speedKey = "autoscroll:" + entry.key
    var speed by remember(restart) { mutableStateOf(0) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(restart) { runCatching { focus.requestFocus() } }
    LaunchedEffect(speed) {
        var last = androidx.compose.runtime.withFrameNanos { it }
        var carry = 0f
        while (speed > 0) {
            val now = androidx.compose.runtime.withFrameNanos { it }
            carry += speed * (now - last) / 1e9f
            last = now
            if (carry >= 1f) {
                list.dispatchRawDelta(carry.toInt().toFloat())
                carry -= carry.toInt()
            }
        }
    }
    Box(Modifier.fillMaxSize().focusRequester(focus).focusable().onKeyEvent {
        if (it.type != KeyEventType.KeyDown) return@onKeyEvent false
        val key = when (it.key) {
            Key.A -> 'a'
            Key.Plus, Key.Equals, Key.NumPadAdd -> '+'
            Key.Minus, Key.NumPadSubtract -> '-'
            else -> return@onKeyEvent false
        }
        speed = AutoScroll.next(speed, key, Options[speedKey, "0"].toIntOrNull() ?: 0)
        if (speed > 0) Options.set(speedKey, speed.toString())
        true
    }, content = content)
}

private class Part(val index: Int, val saved: List<String>?, val pages: List<MangaPage>) {
    val count get() = saved?.size ?: pages.size
}

/** Vertical scroll where the next chapter follows the last page, loaded shortly before it is reached. */
@Composable
private fun ContinuousStrip(store: Store, page: Page.Reader, incognito: Boolean, goTo: (Int) -> Unit) {
    // [reading] is the chapter on screen; the strip begins again only when another one is picked from outside
    var reading by remember { mutableStateOf(page.index) }
    var start by remember { mutableStateOf(page.index) }
    if (page.index != reading) {
        reading = page.index
        start = page.index
    }
    androidx.compose.runtime.key(start) {
        val parts = remember { mutableStateListOf<Part>() }
        var wanted by remember { mutableStateOf(start) }
        var attempt by remember { mutableStateOf(0) }
        var error by remember { mutableStateOf<String?>(null) }
        val list = rememberLazyListState()
        fun following(index: Int): Int? {
            val read = if (Options["skip_read", "off"] == "on") store.get(page.entry).read else emptySet()
            return (index + 1..page.chapters.lastIndex).firstOrNull { page.chapters[it].url !in read }
                ?: (index + 1).takeIf { it <= page.chapters.lastIndex }
        }
        LaunchedEffect(wanted, attempt) {
            if (parts.any { it.index == wanted }) return@LaunchedEffect
            error = null
            val chapter = page.chapters[wanted]
            try {
                val saved = Downloads.files(page.entry, chapter)
                val pages = if (saved != null) emptyList() else Prefetch.take(chapter.url) ?: pagesOf(chapter)
                parts += Part(wanted, saved, pages)
                if (parts.size == 1) {
                    val kept = store.get(page.entry)
                    // Item 0 is the chapter's name
                    if (kept.lastChapter == chapter.url && kept.page > 0) list.scrollToItem(kept.page + 1)
                }
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: "The chapter did not load"
            }
        }
        // Items are named "chapter:page"; the chapter's own name is page -1
        fun place(key: Any?) = (key as? String)?.split(':')?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == 2 }
        val visible = list.layoutInfo.visibleItemsInfo
        val top = place(visible.firstOrNull()?.key)
        val near = parts.isNotEmpty() && (visible.lastOrNull()?.index ?: 0) >= list.layoutInfo.totalItemsCount - 4
        LaunchedEffect(near, parts.size) {
            if (near) following(parts.last().index)?.let { wanted = it }
        }
        LaunchedEffect(top) {
            val (chapterIndex, n) = top ?: return@LaunchedEffect
            if (chapterIndex != reading) {
                reading = chapterIndex
                goTo(chapterIndex)
            }
            if (incognito) return@LaunchedEffect
            delay(1_500)
            val chapter = page.chapters[chapterIndex]
            val current = store.get(page.entry)
            store.put(current.copy(lastChapter = chapter.url, page = n.coerceAtLeast(0), lastReadAt = System.currentTimeMillis()))
            AutoSync.kick()
        }
        // Read once its last page has been on screen
        val done = remember { mutableSetOf<Int>() }
        val scope = rememberCoroutineScope()
        val ended = visible.mapNotNull { place(it.key) }.filter { (i, n) -> parts.any { it.index == i && n == it.count - 1 } }.map { it[0] }
        LaunchedEffect(ended) {
            // On the screen's own scope: scrolling on must not cancel the mark
            if (!incognito) ended.filter { done.add(it) }.forEach { scope.launch { finishChapter(store, page.entry, page.chapters[it]) } }
        }
        AutoScrolled(page.entry, start, list) {
            LazyColumn(Modifier.fillMaxSize().sharpened(), state = list, horizontalAlignment = Alignment.CenterHorizontally) {
                parts.forEach { part ->
                    val chapter = page.chapters[part.index]
                    item(key = "${part.index}:-1") { Text(chapter.name(), Modifier.padding(20.dp), style = MaterialTheme.typography.titleMedium) }
                    items(part.count, key = { "${part.index}:$it" }) { n ->
                        val source = Sources.named(chapter.source.name)
                        val mangaPage = part.pages.getOrNull(n)
                        val url by produceState(part.saved?.get(n), mangaPage) {
                            if (mangaPage != null) {
                                value = if (source == null) mangaPage.url else withContext(Dispatchers.IO) { runCatching { Sources.parser(source).getPageUrl(mangaPage) }.getOrNull() }
                            }
                        }
                        var loaded by remember(url) { mutableStateOf(false) }
                        Picture(
                            url,
                            page.entry.source,
                            Modifier.widthIn(max = Reading.width.dp).fillMaxWidth().heightIn(min = if (loaded) 0.dp else 900.dp).padding(horizontal = (Options["side_padding", "0"].toIntOrNull() ?: 0).dp),
                            ContentScale.FillWidth,
                            crisp = true,
                        ) { loaded = true }
                    }
                }
                item(key = "end") {
                    Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) {
                        when {
                            error != null -> Button(onClick = { attempt++ }) { Label("Try again: $error") }
                            parts.isEmpty() || following(parts.last().index) != null -> CircularProgressIndicator()
                            else -> Text("No more chapters")
                        }
                    }
                }
            }
        }
    }
}

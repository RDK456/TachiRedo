package app.tachiredo.desktop

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.koitharu.kotatsu.parsers.model.MangaChapter
import java.net.URLDecoder
import java.time.LocalDate
import java.time.ZoneId
import java.util.Base64

/** Go to page, undo a jump, two pages side by side and the magnifier. */
internal class ReaderTools {
    var asking by mutableStateOf(false)
    var from by mutableStateOf<Int?>(null)
    var double by mutableStateOf(Options["double_page", "off"] == "on")

    fun book() {
        double = !double
        Options.set("double_page", if (double) "on" else "off")
    }
    var magnify by mutableStateOf(false)
    var text by mutableStateOf(false)
    var copyLink: () -> Unit = {}
    var bubbles by mutableStateOf(false)
    var pages by mutableStateOf(false)
    var quote by mutableStateOf(false)
    var markAd: () -> Unit = {}
    var notice by mutableStateOf("")
    var inPlace by mutableStateOf(false)
    var versions by mutableStateOf(false)

    private var swallowEscape = false

    fun key(e: KeyEvent, undo: (Int) -> Unit): Boolean {
        if (e.key == Key.Escape) {
            if (e.type == KeyEventType.KeyDown && (bubbles || inPlace || versions)) {
                bubbles = false
                inPlace = false
                versions = false
                swallowEscape = true
                return true
            }
            // The window goes back a page on the release: that one belongs to the overlay too
            if (e.type == KeyEventType.KeyUp && swallowEscape) {
                swallowEscape = false
                return true
            }
        }
        if (e.type != KeyEventType.KeyDown) return false
        when {
            e.isCtrlPressed && e.key == Key.Z -> from?.let { from = null; undo(it) } ?: return false
            e.isCtrlPressed -> return false
            e.key == Key.G -> asking = true
            e.key == Key.D -> book()
            e.key == Key.M -> magnify = !magnify
            e.key == Key.T -> text = true
            e.key == Key.L -> copyLink()
            e.key == Key.B -> bubbles = !bubbles
            e.key == Key.P -> pages = true
            e.key == Key.Q -> quote = true
            e.key == Key.X -> markAd()
            e.key == Key.O -> inPlace = !inPlace
            e.key == Key.V -> versions = !versions
            e.key == Key.N -> Music.toggle()
            else -> return false
        }
        return true
    }
}

@Composable
internal fun GoToPage(tools: ReaderTools, count: Int, current: () -> Int, go: (Int) -> Unit) {
    if (!tools.asking) return
    var text by remember { mutableStateOf("") }
    val target = text.toIntOrNull()?.takeIf { it in 1..count }
    fun jump() {
        if (target == null) return
        tools.asking = false
        tools.from = current()
        go(target - 1)
    }
    AlertDialog(
        onDismissRequest = { tools.asking = false },
        title = { Text("Go to page (1 to $count)") },
        text = { OutlinedTextField(text, { text = it }, singleLine = true) },
        confirmButton = { TextButton(enabled = target != null, onClick = ::jump) { Text("Go") } },
        dismissButton = { TextButton({ tools.asking = false }) { Text("Cancel") } },
    )
}

private val sharpen by lazy {
    org.jetbrains.skia.ImageFilter.makeMatrixConvolution(
        3, 3, floatArrayOf(0f, -0.35f, 0f, -0.35f, 2.4f, -0.35f, 0f, -0.35f, 0f), 1f, 0f, 1, 1,
        org.jetbrains.skia.FilterTileMode.CLAMP, false, null, null,
    ).asComposeRenderEffect()
}

/** "Sharpen blurry pages" from the reader settings. */
internal fun Modifier.sharpened(): Modifier =
    if (Options["sharpen", "off"] == "on") graphicsLayer { renderEffect = sharpen } else this

/** While the magnifier is on, the page is drawn larger around the mouse. */
@Composable
internal fun Modifier.magnifier(on: Boolean): Modifier {
    var origin by remember { mutableStateOf(TransformOrigin.Center) }
    if (!on) return this
    return pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent()
                if (event.type == PointerEventType.Move && size.width > 0 && size.height > 0) {
                    val at = event.changes.first().position
                    origin = TransformOrigin((at.x / size.width).coerceIn(0f, 1f), (at.y / size.height).coerceIn(0f, 1f))
                }
            }
        }
    }.graphicsLayer {
        scaleX = 2.2f
        scaleY = 2.2f
        transformOrigin = origin
    }
}

internal fun isText(source: String) =
    Sources.named(source)?.contentType.let { it == org.koitharu.kotatsu.parsers.model.ContentType.NOVEL || it == org.koitharu.kotatsu.parsers.model.ContentType.BOOK }

/** The paragraphs of a chapter body, which the parsers hand over as one data:text/html address. */
internal fun paragraphs(data: String): List<String> {
    val payload = data.substringAfter(',')
    val html = if (data.substringBefore(',').endsWith("base64")) Base64.getMimeDecoder().decode(payload).decodeToString()
    else URLDecoder.decode(payload.replace("+", "%2B"), "UTF-8")
    val marked = html.replace(Regex("(?i)<br\\s*/?>|</p>"), "\n")
    return Jsoup.parseBodyFragment(marked).body().wholeText().lines().map { it.trim() }.filter { it.isNotEmpty() }
}

@Composable
internal fun NovelChapter(store: Store, page: Page.Reader, chapter: MangaChapter, incognito: Boolean, next: (() -> Unit)?) {
    val text by produceState<Result<List<String>>?>(null, chapter.url) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val parser = Sources.parser(Sources.named(page.entry.source)!!)
                paragraphs(parser.getPageUrl(parser.getPages(chapter).single()))
            }
        }
    }
    val result = text
    val lines = result?.getOrNull()
    when {
        result == null -> Skeleton()
        lines == null -> Text(result.exceptionOrNull()?.message ?: "Could not load", Modifier.padding(24.dp))
        else -> {
            androidx.compose.runtime.LaunchedEffect(chapter.url) {
                if (!incognito) store.put(store.get(page.entry).copy(lastChapter = chapter.url, lastReadAt = System.currentTimeMillis()))
            }
            SelectionContainer {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    LazyColumn(Modifier.widthIn(max = 760.dp).padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        items(lines) { Text(it, style = MaterialTheme.typography.bodyLarge, color = androidx.compose.ui.graphics.Color(0xFFD8D2C6)) }
                        item {
                            Button(
                                enabled = next != null,
                                modifier = Modifier.padding(vertical = 24.dp),
                                onClick = {
                                    if (!incognito) store.get(page.entry).let { store.put(it.copy(read = it.read + chapter.url)) }
                                    next?.invoke()
                                },
                            ) { Text("Next chapter") }
                        }
                    }
                }
            }
        }
    }
}

/** When the next chapter is likely, from the gaps between the last few releases. Null when there is too little to go by. */
internal fun nextRelease(uploads: List<Long>): Long? {
    val days = uploads.filter { it > 0 }.map { it / 86_400_000L }.distinct().sorted().takeLast(9)
    if (days.size < 3) return null
    val gaps = days.zipWithNext { a, b -> b - a }.sorted()
    return (days.last() + gaps[gaps.size / 2]) * 86_400_000L
}

@Composable
internal fun ComingUp(store: Store, open: (Entry) -> Unit, close: () -> Unit) {
    val rows by produceState<List<Pair<Long, Entry>>?>(null) {
        value = withContext(Dispatchers.IO) {
            store.entries.filter { it.saved && !it.source.startsWith(PHONE_ONLY) && !isText(it.source) }
                .sortedByDescending { it.lastReadAt }.take(40)
                .mapNotNull { e ->
                    runCatching { kotlinx.coroutines.withTimeout(15_000) { nextRelease(details(e).chapters.orEmpty().map { it.uploadDate }) } }
                        .getOrNull()?.let { it to e }
                }
                // Long past the usual day means a break or an ending, not a release to wait for
                .filter { it.first > System.currentTimeMillis() - 7 * 86_400_000L }
                .sortedBy { it.first }
        }
    }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Coming up") },
        confirmButton = { TextButton(close) { Text("Close") } },
        text = {
            val found = rows
            when {
                found == null -> Text("Checking release days of your titles. This takes a minute.")
                found.isEmpty() -> Text("No release days could be worked out.")
                else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(found) { (at, e) ->
                        val day = java.time.Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate()
                        Row(Modifier.clickable { close(); open(e) }.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(if (day <= LocalDate.now()) "Due now" else "~ $day", Modifier.widthIn(min = 100.dp), color = MaterialTheme.colorScheme.primary)
                            Text(e.title, maxLines = 1)
                        }
                    }
                }
            }
        },
    )
}

@Composable
internal fun WelcomeBack(entry: Entry, chapters: List<MangaChapter>, read: (Int) -> Unit) {
    val days = (System.currentTimeMillis() - entry.lastReadAt) / 86_400_000L
    val at = chapters.indexOfFirst { it.url == entry.lastChapter }
    if (entry.lastReadAt <= 0 || days < 14 || at < 0) return
    Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.primaryContainer) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Last read $days days ago, at chapter ${at + 1} of ${chapters.size}.", color = MaterialTheme.colorScheme.onPrimaryContainer)
            TextButton({ read(at) }) { Text("Read it again for a recap") }
        }
    }
}

@Composable
internal fun DeleteReadDownloads(entry: Entry, chapters: List<MangaChapter>) {
    val scope = rememberCoroutineScope()
    var done by remember { mutableStateOf<Int?>(null) }
    androidx.compose.material3.OutlinedButton(onClick = {
        scope.launch {
            done = withContext(Dispatchers.IO) {
                chapters.filter { it.url in entry.read && it.url !in entry.bookmarks && Downloads.has(entry, it) }
                    .onEach { Downloads.remove(entry, it) }.size
            }
        }
    }) { Text(done?.let { "Deleted $it read chapters" } ?: "Delete read downloads") }
}

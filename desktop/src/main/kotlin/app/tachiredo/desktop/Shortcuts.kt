@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package app.tachiredo.desktop

import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.ContextMenuItem
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog

internal val LocalStore = staticCompositionLocalOf<Store?> { null }

internal object Nav {
    /** A page handed over from another device, waiting for its title to load. */
    var link: ReadLink? = null

    var palette by mutableStateOf(false)
    var help by mutableStateOf(false)

    /** Words handed to Browse's search by the Ctrl+K box; taken once. */
    var search by mutableStateOf<String?>(null)
}

private val shortcutTabs = listOf(
    Key.One to (Page.Home to "Home"), Key.Two to (Page.Library to "Library"), Key.Three to (Page.Explore to "Explore"),
    Key.Four to (Page.Discover to "Discover"), Key.Five to (Page.Browse to "Browse"), Key.Six to (Page.Updates to "Updates"),
    Key.Seven to (Page.History to "History"), Key.Eight to (Page.Downloads to "Downloads"), Key.Nine to (Page.Settings to "Settings"), Key.Zero to (Page.Extras to "Extras"),
)

internal fun shortcut(e: KeyEvent, go: (Page) -> Unit): Boolean {
    if (e.type != KeyEventType.KeyDown) return false
    if (e.isCtrlPressed) {
        if (e.key == Key.K) { Nav.palette = true; return true }
        if (e.key == Key.Slash) { Nav.help = true; return true }
        shortcutTabs.firstOrNull { it.first == e.key }?.let { go(it.second.first); return true }
        return false
    }
    if (e.key == Key.F1 || (e.key == Key.Slash && e.isShiftPressed)) { Nav.help = true; return true }
    return false
}

internal class Command(val label: String, val run: () -> Unit)

/** What Ctrl+K offers for [text]: pages first, then library titles, then a search of every source. */
internal fun commands(text: String, library: List<Entry>, go: (Page) -> Unit): List<Command> {
    val q = text.trim()
    ReadLink.parse(q)?.let { link ->
        val entry = library.firstOrNull { it.title.equals(link.title, ignoreCase = true) }
            ?: return listOf(Command("\"${link.title}\" is not in this library. Search for it") { Nav.search = link.title; go(Page.Browse) })
        return listOf(Command("Open ${entry.title}, page ${link.page + 1}") { Nav.link = link; go(Page.Details(entry)) })
    }
    val pages = shortcutTabs.map { it.second }.filter { it.second.contains(q, true) }.map { (page, name) -> Command(name) { go(page) } }
    val titles = Vault.visible(library).filter { it.saved && q.isNotEmpty() && it.title.contains(q, true) }
        .sortedByDescending { it.lastReadAt }.take(12).map { e -> Command(e.title) { go(Page.Details(e)) } }
    val search = if (q.isEmpty()) emptyList() else listOf(Command("Search all sources for \"$q\"") { Nav.search = q; go(Page.Browse) })
    return pages + titles + search
}

@Composable
internal fun Overlays(store: Store, go: (Page) -> Unit) {
    if (Nav.help) AlertDialog(
        onDismissRequest = { Nav.help = false },
        confirmButton = { TextButton({ Nav.help = false }) { Text("Close") } },
        title = { Text("Keyboard shortcuts") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    "Ctrl K" to "Search anything", "Ctrl 1 … 9" to "Switch tab", "Ctrl 0" to "Extras", "Esc" to "Back", "F11" to "Maximise",
                    "← →, Space" to "Turn the page", "G" to "Go to page", "Ctrl Z" to "Undo a jump", "D" to "Two pages side by side",
                    "M" to "Magnifier", "T" to "Translate the page", "B" to "Zoom speech bubbles", "P" to "All pages", "Q" to "Quote card", "X" to "This page is an ad", "O" to "English over the page", "V" to "Compare with other sources", "N" to "Reading music", "A  + -" to "Auto-scroll and its speed", "L" to "Copy a link to this page for another device", "F1" to "This list", "Right click" to "Menu on a cover",
                ).forEach { (key, what) ->
                    Row { Text(key, Modifier.width(130.dp), color = MaterialTheme.colorScheme.primary); Text(what) }
                }
            }
        },
    )
    if (Nav.palette) Dialog(onDismissRequest = { Nav.palette = false }) {
        var text by remember { mutableStateOf("") }
        var at by remember { mutableStateOf(0) }
        val found = commands(text, store.entries, go)
        val focus = remember { FocusRequester() }
        val list = rememberLazyListState()
        LaunchedEffect(Unit) { focus.requestFocus() }
        LaunchedEffect(at) { if (found.isNotEmpty()) list.animateScrollToItem(at.coerceIn(found.indices)) }
        fun run(c: Command) { Nav.palette = false; c.run() }
        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.width(560.dp).padding(14.dp)) {
                OutlinedTextField(
                    text, { text = it; at = 0 }, placeholder = { Text("A title, a page, or words to search for") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().focusRequester(focus).onPreviewKeyEvent {
                        if (it.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (it.key) {
                            Key.DirectionDown -> { at = (at + 1).coerceAtMost(found.lastIndex); true }
                            Key.DirectionUp -> { at = (at - 1).coerceAtLeast(0); true }
                            Key.Enter, Key.NumPadEnter -> { found.getOrNull(at)?.let(::run); true }
                            Key.Escape -> { Nav.palette = false; true }
                            else -> false
                        }
                    },
                )
                LazyColumn(Modifier.heightIn(max = 380.dp).padding(top = 8.dp), list) {
                    itemsIndexed(found) { i, c ->
                        Text(
                            c.label,
                            Modifier.fillMaxWidth()
                                .background(if (i == at) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(10.dp))
                                .clickable { run(c) }.padding(10.dp),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/** Right click on a cover: open it, keep or drop it, mark it, see it on the site. */
@Composable
internal fun CoverMenu(entry: Entry, open: (() -> Unit)?, content: @Composable () -> Unit) {
    val store = LocalStore.current
    if (store == null || open == null) return content()
    ContextMenuArea(items = {
        val now = store.get(entry)
        listOfNotNull(
            ContextMenuItem("Open", open),
            ContextMenuItem(if (now.saved) "Remove from library" else "Add to library") { store.put(now.copy(saved = !now.saved, removed = now.saved)) },
            if (now.lastReadAt > 0) ContextMenuItem("Remove from history") { store.put(now.copy(lastReadAt = 0, lastChapter = null)) } else null,
            now.publicUrl.takeIf { it.startsWith("http") }?.let { url -> ContextMenuItem("Open in browser") { runCatching { java.awt.Desktop.getDesktop().browse(java.net.URI(url)) } } },
            ContextMenuItem("Copy title") {
                runCatching { java.awt.Toolkit.getDefaultToolkit().systemClipboard.setContents(java.awt.datatransfer.StringSelection(now.title), null) }
            },
        )
    }, content = content)
}

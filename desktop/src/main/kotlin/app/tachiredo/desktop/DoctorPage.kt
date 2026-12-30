@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)

package app.tachiredo.desktop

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

@Composable
internal fun DoctorPage(store: Store, stack: MutableList<Page>) {
    val scope = rememberCoroutineScope()
    val saved = store.entries.filter { it.saved }
    val skip = Doctor.skipped()
    val only = remember { Doctor.only.also { Doctor.only = null } }
    val library = saved.filter { it.key !in skip && (only == null || it.key in only) }
    var showSkipped by remember { mutableStateOf(false) }
    var full by remember { mutableStateOf(false) }
    var scanning by remember { mutableStateOf(false) }
    val checked = remember { mutableStateListOf<Checked>() }
    var finding by remember { mutableStateOf(false) }
    // Stop ends the run where it is: what was checked or found so far stays on the page
    var running by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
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
                    OutlinedButton(onClick = { stack.add(Page.Duplicates) }) { Label("Find duplicates") }
                    OutlinedButton(onClick = { stack.add(Page.Log) }) { Label("Log of fixes and tracking") }
                }
                Text("Finds titles whose source no longer works or whose cover is gone, and offers a source with the same title and as many chapters or more. Nothing changes until you approve it.", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(!full, { full = false }, { Text("Quick") })
                    FilterChip(full, { full = true }, { Text("Full") })
                    Button(enabled = !scanning && library.isNotEmpty(), onClick = {
                        checked.clear(); proposals.clear(); chosen.clear(); message = null
                        scanning = true
                        running = scope.launch {
                            try {
                                // A title from a phone extension only needs that extension: install it before calling the title broken
                                if (library.any { it.source.startsWith(PHONE_ONLY) }) {
                                    message = "Installing extensions your phone uses…"
                                    try {
                                        if (Suwayomi.url == "http://127.0.0.1:4567" || Suwayomi.url.isEmpty()) Engine.start()
                                        Suwayomi.loadSources()
                                        val missing = Suwayomi.missingExtensions(library)
                                        if (missing.isNotEmpty()) Suwayomi.installMissing(missing.keys)
                                        store.replace(Suwayomi.adopt(store.entries))
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        Log.add("Extensions", "Could not install missing extensions", e.message.orEmpty())
                                    }
                                    message = null
                                }
                                Doctor.scan(Suwayomi.adopt(library), full) { checked.add(it) }
                            } finally {
                                Log.add("Scan", "${checked.size} titles checked", "${checked.count { it.health != Health.FINE }} need attention")
                                scanning = false
                            }
                        }
                    }) { Text("Scan ${library.size} titles") }
                    if (scanning || finding) OutlinedButton(onClick = { running?.cancel() }) { Label("Stop here, keep results", Icons.Rounded.Close) }
                    if (scanning || checked.isNotEmpty()) Text("${checked.size} of ${library.size} checked, ${broken.size} need attention")
                }
                if (!scanning && broken.isNotEmpty()) {
                    Button(enabled = !finding, onClick = {
                        finding = true
                        running = scope.launch {
                            try {
                                val targets = Doctor.targets(checked)
                                val gate = kotlinx.coroutines.sync.Semaphore(3)
                                broken.map { c ->
                                    launch {
                                        gate.withPermit {
                                            val p = Doctor.propose(c, targets)
                                            proposals[c.entry.key] = p
                                            // A near name is offered unticked
                                            if (p != null && p.sure) chosen.add(c.entry.key)
                                        }
                                    }
                                }.forEach { it.join() }
                            } finally {
                                finding = false
                            }
                        }
                    }) { Text(if (finding) "Looking…" else "Find fixes") }
                    if (finding && Doctor.searching.isNotEmpty()) Text("Asking ${Doctor.searching}", style = MaterialTheme.typography.bodySmall)
                }
                val applying = rememberCoroutineScope()
                if (chosen.isNotEmpty()) {
                    Button(onClick = {
                        val picked = chosen.toList()
                        val todo = picked.mapNotNull { proposals[it] }
                        chosen.clear()
                        proposals.keys.removeAll(picked.toSet())
                        message = "Fixing ${picked.size}…"
                        applying.launch {
                            withContext(Dispatchers.IO) { todo.forEach { it.apply(store) } }
                            message = "Fixed ${picked.size}. Sync with phone on Home sends the moves there."
                            checked.removeAll { it.entry.key in picked }
                        }
                    }) { Text("Apply ${chosen.size} fixes") }
                }
                message?.let { Text(it) }
                val left = saved.filter { it.key in skip }
                if (left.isNotEmpty()) {
                    TextButton(onClick = { showSkipped = !showSkipped }) { Text("Excluded from scans (${left.size})") }
                    if (showSkipped) {
                        left.forEach { entry ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(entry.title, Modifier.weight(1f), maxLines = 1)
                                TextButton(onClick = { Doctor.skip(entry.key, false) }) { Text("Scan again") }
                            }
                        }
                    }
                }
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
                            Health.NO_SOURCE -> when {
                                !c.entry.source.startsWith(PHONE_ONLY) -> "Source not on this PC"
                                Suwayomi.sources.isEmpty() -> "Needs a phone extension: set up extensions in Settings, Browse, Extensions"
                                else -> "Its phone extension is not in your repositories: add the repository your phone uses"
                            }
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
                TextButton(onClick = {
                    Doctor.skip(c.entry.key, true)
                    chosen.remove(c.entry.key)
                    checked.remove(c)
                }) { Text("Don't scan") }
            }
        }
    }
}

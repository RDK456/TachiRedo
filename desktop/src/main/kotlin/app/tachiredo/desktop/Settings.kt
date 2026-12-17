package app.tachiredo.desktop

import androidx.compose.foundation.clickable
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext

/** The phone's settings, in its order: a list of sections, each with titled groups, some with a screen of their own. */
internal enum class SettingsSection(val title: String, val summary: String, val icon: ImageVector, val keywords: String = "") {
    APPEARANCE("Appearance", "Colours, full screen, monitor", Icons.Rounded.Palette, "theme accent colour color monitor window fullscreen"),
    LIBRARY("Library", "Filter, sort and display, statistics", Icons.Rounded.CollectionsBookmark, "category sort filter display cover grid statistics"),
    READER("Reader", "Reading mode and page width", Icons.Rounded.AutoStories, "reading mode webtoon vertical page width zoom"),
    DOWNLOADS("Downloads", "Saving chapters on this PC", Icons.Rounded.Download, "download save offline automatic"),
    TRACKING("Tracking", "AniList, MyAnimeList, Kitsu, Hardcover", Icons.Rounded.Sync, "tracker sign in anilist mal kitsu hardcover"),
    BROWSE("Browse", "Extensions and sources", Icons.Rounded.Explore, "extension repository suwayomi server source"),
    DATA("Data and storage", "Backup, sync, cover cache", Icons.Rounded.Storage, "backup restore sync telegram phone cache storage"),
    SECURITY("Security and privacy", "App lock, incognito", Icons.Rounded.Security, "lock pin incognito privacy"),
    ADVANCED("Advanced", "Scan, fix and track the library, log", Icons.Rounded.Code, "scan fix log tools"),
    ABOUT("About", "Version and updates", Icons.Rounded.Info, "version update"),
}

/** Where the settings page is: nothing for the list, a section, and a screen inside it. Escape goes one step up. */
internal object SettingsNav {
    val path = mutableStateListOf<String>()
    fun pop(): Boolean = path.isNotEmpty().also { if (it) path.removeAt(path.lastIndex) }
}

@Composable
internal fun SettingsPage(store: Store, go: (Page) -> Unit) {
    val section = SettingsNav.path.firstOrNull()?.let { n -> SettingsSection.entries.firstOrNull { it.name == n } }
    if (section == null) SettingsList() else SectionPage(section, store, go)
}

@Composable
private fun SettingsList() {
    var query by remember { mutableStateOf("") }
    val shown = SettingsSection.entries.filter { query.isBlank() || "${it.title} ${it.summary} ${it.keywords}".contains(query, ignoreCase = true) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(28.dp), verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        item { Box(Modifier.widthIn(max = 760.dp).fillMaxWidth()) { Heading("Settings") } }
        item {
            OutlinedTextField(
                query, { query = it }, singleLine = true, placeholder = { Text("Search settings") },
                leadingIcon = { Icon(Icons.Rounded.Search, null) }, shape = RoundedCornerShape(24.dp),
                modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth().padding(vertical = 12.dp),
            )
        }
        items(shown, key = { it.name }) { s -> Pref(s.icon, s.title, s.summary) { SettingsNav.path.add(s.name) } }
    }
}

@Composable
private fun SectionPage(section: SettingsSection, store: Store, go: (Page) -> Unit) {
    val sub = SettingsNav.path.getOrNull(1)
    if (section == SettingsSection.BROWSE && sub == "Extensions") {
        // The panel scrolls by itself and has its own heading and Back: it must not sit inside another scrolling list
        ExtensionsPanel(store, back = { SettingsNav.pop() })
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(28.dp), verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        item { Header(section.title) }
        when (section) {
            SettingsSection.APPEARANCE -> {
                item { Group("Theme") { AppearanceCard() } }
                item { Group("Size and background") { LookCard() } }
                item { Group("Top bar and window") { InterfaceOptionsCard() } }
                item { Group("Window") { DisplayCard() } }
            }
            SettingsSection.LIBRARY -> {
                item { Group("Library view") { LibraryViewRow() } }
                item { Group("Updates and categories") { LibraryOptionsCard() } }
                item { Group("Statistics") { StatsCard(store) } }
            }
            SettingsSection.READER -> {
                item { Group("Page") { ReaderOptionsCard() } }
                item {
                    Group("Reading mode") {
                        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ReadingMode.entries.forEach { m -> FilterChip(Reading.mode == m, { Reading.mode = m }, { Text(m.label) }, leadingIcon = { Icon(m.icon, null) }) }
                        }
                    }
                }
                item {
                    Group("Page width") {
                        Text("${Reading.width} px", style = MaterialTheme.typography.bodyMedium)
                        Slider(Reading.width.toFloat(), { Reading.width = (it / 50).toInt() * 50 }, valueRange = 400f..1600f, modifier = Modifier.widthIn(max = 520.dp))
                    }
                }
            }
            SettingsSection.DOWNLOADS -> {
                item { Group("Automatic") { AutoDownloadCard() } }
                item { Group("Delete chapters") { DeleteOptionCard() } }
                item { Group("Speed") { DownloadOptionsCard() } }
                item { Group("Saved chapters") { Pref(Icons.Rounded.Download, "Saved on this PC", "Open the Downloads page") { go(Page.Downloads) } } }
            }
            SettingsSection.TRACKING -> {
                item { Group("Progress") { TrackingOptionsCard() } }
                item {
                    Group("Services") {
                        allTrackers.forEach { TrackerCard(it) }
                        Text("Other trackers (ComicK, MangaBaka and more) are tracked on the phone; their status shows on each title here.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            SettingsSection.BROWSE -> {
                item { Group("Browse list") { BrowseOptionsCard() } }
                item { Group("Extensions") { Pref(Icons.Rounded.Explore, "Extensions", "Engine ${Engine.summary.lowercase()}; add repositories, install extensions") { SettingsNav.path.add("Extensions") } } }
                item {
                    Group("Sources") {
                        Text("${Sources.all.size} built-in sources, ${Suwayomi.sources.size} from the server", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            SettingsSection.DATA -> {
                item { Group("Backup") { BackupCard(store) } }
                item { Group("Automatic backups") { BackupOptionsCard(store) } }
                item {
                    Group("Sync") {
                        SyncChoiceCard()
                        when (Drive.service) { "drive" -> DriveCard(); "webdav" -> WebDavCard(); "cloudflare" -> androidx.compose.runtime.key("cloudflare") { WebDavCard() }; else -> TelegramCard() }
                        PrivateSyncSettings(store)
                        Text("Phone sync file: ${store.syncFile?.path ?: "not chosen yet (Home, Sync with phone)"}", style = MaterialTheme.typography.bodySmall)
                    }
                }
                item { Group("Storage") { CoverCacheRow() } }
            }
            SettingsSection.SECURITY -> {
                item { Group("App lock") { LockCard() } }
                item { Group("Locking and privacy") { SecurityOptionsCard() } }
                item { Group("Privacy") { PrivacyCard() } }
            }
            SettingsSection.ADVANCED -> {
                item { Group("This app") { AdvancedOptionsCard() } }
                item { Group("Network") { NetworkOptionsCard() } }
                item { Group("Clean up") { CleanupCard(store) } }
                item {
                    Group("Library tools") {
                        Pref(Icons.Rounded.Sync, "Scan, fix and track library", "Find titles that no longer load and move them") { go(Page.Doctor) }
                        Pref(Icons.Rounded.Info, "Log of fixes and tracking", "What was fixed, moved or tracked") { go(Page.Log) }
                    }
                }
            }
            SettingsSection.ABOUT -> {
                item { Group("Version") { Text("TachiRedo $VERSION", style = MaterialTheme.typography.titleMedium); UpdateCard() } }
            }
        }
    }
}

@Composable
private fun LibraryViewRow() {
    var open by remember { mutableStateOf(false) }
    if (open) LibraryOptionsDialog { open = false }
    Pref(Icons.Rounded.CollectionsBookmark, "Filter, sort and display", "${LibraryView.sort.label}, ${LibraryView.display.label}") { open = true }
}

@Composable
private fun CoverCacheRow() {
    val loader = SingletonImageLoader.get(LocalPlatformContext.current)
    var size by remember { mutableStateOf(loader.diskCache?.size ?: 0L) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Covers kept on disk: ${size / (1024 * 1024)} MB", Modifier.weight(1f))
        OutlinedButton(onClick = { loader.diskCache?.clear(); loader.memoryCache?.clear(); size = loader.diskCache?.size ?: 0L }) { Label("Clear") }
    }
}

@Composable
private fun Header(title: String) {
    Row(Modifier.widthIn(max = 760.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        IconButton(onClick = { SettingsNav.pop() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
        Text(title, style = MaterialTheme.typography.headlineSmall)
    }
}

/** A titled group inside a section, as the phone's preference groups are. */
@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    Column(Modifier.widthIn(max = 760.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        content()
    }
}

/** One row: a round icon, a title, a line under it, and a chevron. */
@Composable
private fun Pref(icon: ImageVector, title: String, summary: String, onClick: () -> Unit) {
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val tone by androidx.compose.animation.animateColorAsState(
        if (hovered) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer,
        androidx.compose.animation.core.tween(150),
    )
    val lift by androidx.compose.animation.core.animateFloatAsState(if (hovered) 1.01f else 1f, androidx.compose.animation.core.spring(stiffness = 600f))
    Surface(
        shape = RoundedCornerShape(16.dp), color = tone,
        modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()
            .graphicsLayer { scaleX = lift; scaleY = lift }
            .clip(RoundedCornerShape(16.dp))
            .hoverable(source)
            .pointerHoverIcon(androidx.compose.ui.input.pointer.PointerIcon.Hand)
            .clickable(onClick = onClick),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(42.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer) }
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

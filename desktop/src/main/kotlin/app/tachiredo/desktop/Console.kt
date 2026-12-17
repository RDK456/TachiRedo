package app.tachiredo.desktop

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Sync
import kotlinx.coroutines.launch
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.Instant
import java.time.ZoneId

/** The places of the app, as the tabs across the top (like a console's home screen). */
internal val tabs = listOf(
    Triple(Page.Home, Icons.Rounded.Home, "Home"),
    Triple(Page.Library, Icons.Rounded.LibraryBooks, "Library"),
    Triple(Page.Explore, Icons.Rounded.Explore, "Explore"),
    Triple(Page.Discover, Icons.Rounded.AutoAwesome, "Discover"),
    Triple(Page.Browse, Icons.Rounded.Search, "Browse"),
    Triple(Page.Updates, Icons.Rounded.NewReleases, "Updates"),
    Triple(Page.History, Icons.Rounded.History, "History"),
    Triple(Page.Downloads, Icons.Rounded.Download, "Downloads"),
    Triple(Page.Extras, Icons.Rounded.Widgets, "Extras"),
    Triple(Page.Settings, Icons.Rounded.Settings, "Settings"),
)

/** The bar at the top: the app on the left, the tabs as pills, the time and full screen on the right. */
@Composable
internal fun TopBar(page: Page, go: (Page) -> Unit, fullscreen: () -> Unit) {
    val time by produceState(LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))) {
        while (true) {
            value = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))
            delay(20_000)
        }
    }
    Row(
        Modifier.fillMaxWidth()
            .then(if (Accent.paper) Modifier.padding(16.dp, 12.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface).padding(horizontal = 14.dp, vertical = 6.dp) else Modifier.padding(horizontal = if (LocalCompact.current) 14.dp else 28.dp, vertical = 14.dp)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (LocalCompact.current) 8.dp else 18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), Alignment.Center) {
                Icon(Icons.Rounded.MenuBook, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            }
            if (!LocalCompact.current) Text("TachiRedo", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
        }
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f), Alignment.Center) {
            // Ten labels need about this much; with less, only the open tab keeps its word
            val room = maxWidth >= 1180.dp
            Row(horizontalArrangement = Arrangement.spacedBy(if (LocalCompact.current) 0.dp else 6.dp)) {
                val compact = LocalCompact.current
                tabs.filter { (target, _, _) ->
                    !(target == Page.Updates && Options["hide_updates", "off"] == "on") && !(target == Page.History && Options["hide_history", "off"] == "on")
                }.forEach { (target, icon, name) ->
                    val label = if (Options["tab_labels", "on"] == "on" && (room || page == target)) name else ""
                    Tip(name) { Tab(page == target, icon, label, compact) { go(target) } }
                }
            }
        }
        LocalStore.current?.let { SyncButton(it, compact = true) }
        Tip("Maximise (F11)") {
            IconButton(onClick = fullscreen) { Icon(Icons.Rounded.Fullscreen, "Full screen", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Text(time, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Syncs with the service chosen in Settings, and says how it went. */
@Composable
internal fun SyncButton(store: Store, compact: Boolean = false) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var busy by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var result by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    val run: () -> Unit = {
        if (!busy) scope.launch {
            busy = true
            result = try {
                if (syncReady) AutoSync.now(store) else "Sync is not set up yet. Choose Cloudflare, Telegram, Google Drive or WebDAV in Settings, Data, Sync."
            } finally { busy = false }
        }
    }
    val icon: @Composable () -> Unit = {
        if (busy) androidx.compose.material3.CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        else Icon(Icons.Rounded.Sync, "Sync now", tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (compact) Tip("Sync now") { IconButton(onClick = run) { icon() } }
    else androidx.compose.material3.OutlinedButton(onClick = run) {
        icon()
        Text(if (busy) "Syncing…" else "Sync now", Modifier.padding(start = 8.dp))
    }
    result?.let {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { result = null },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { result = null }) { Text("OK") } },
            title = { Text("Sync") },
            text = { Text(it) },
        )
    }
}

@Composable
private fun Tab(selected: Boolean, icon: ImageVector, name: String, compact: Boolean, onClick: () -> Unit) {
    val fill by animateFloatAsState(if (selected) 1f else 0f, tween(260), label = "tab")
    val scheme = MaterialTheme.colorScheme
    // On paper the open tab is the red pill
    val box = if (Accent.paper) scheme.primary else scheme.primaryContainer
    val on = if (Accent.paper) scheme.onPrimary else scheme.onPrimaryContainer
    Row(
        Modifier.clip(RoundedCornerShape(50))
            .background(box.copy(alpha = fill))
            .clickable(onClick = onClick).padding(horizontal = if (compact) 10.dp else 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, name, Modifier.size(18.dp), tint = if (selected) on else scheme.onSurfaceVariant)
        if (!compact || selected) Text(
            name, style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) on else scheme.onSurfaceVariant,
        )
    }
}

private fun ago(ms: Long): String {
    if (ms <= 0) return "Not started"
    val days = java.time.Duration.between(Instant.ofEpochMilli(ms), Instant.now()).toDays()
    return when {
        days <= 0 -> "Today"
        days == 1L -> "Yesterday"
        days < 30 -> "$days days ago"
        else -> Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate().toString()
    }
}

/**
 * The big stage on Home: the focused title's cover fills the background, a row of tiles runs across it with the
 * focused one raised, and what is known about it sits underneath. Arrow keys, the mouse and a click all work.
 */
@Composable
internal fun Launcher(items: List<Entry>, open: (Entry) -> Unit, modifier: Modifier = Modifier) {
    if (items.isEmpty()) return
    var index by remember { mutableStateOf(0) }
    val safe = index.coerceIn(0, items.lastIndex)
    val current = items[safe]
    val list = rememberLazyListState()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    LaunchedEffect(safe) { list.animateScrollToItem((safe - 1).coerceAtLeast(0)) }
    Box(
        modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).focusRequester(focus).focusable().onKeyEvent {
            if (it.type != KeyEventType.KeyDown) return@onKeyEvent false
            when (it.key) {
                Key.DirectionRight -> { index = (safe + 1).coerceAtMost(items.lastIndex); true }
                Key.DirectionLeft -> { index = (safe - 1).coerceAtLeast(0); true }
                Key.Enter -> { open(current); true }
                else -> false
            }
        },
    ) {
        // The cover, large and blurred, behind everything; it fades from one title to the next
        Crossfade(current, animationSpec = tween(700), label = "stage") { shown ->
            Box(Modifier.fillMaxSize()) {
                Picture(shown.cover, shown.source, Modifier.fillMaxSize().graphicsLayer { scaleX = 1.25f; scaleY = 1.25f; alpha = 0.75f }, small = true)
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.35f), Color.Black.copy(alpha = 0.15f), MaterialTheme.colorScheme.background))))
                Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent))))
            }
        }
        Column(Modifier.fillMaxSize().padding(vertical = 26.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
            LazyRow(
                state = list,
                modifier = Modifier.fillMaxWidth().height(300.dp),
                contentPadding = PaddingValues(horizontal = 32.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                itemsIndexed(items, key = { _, e -> "tile" + e.key }) { n, entry ->
                    Tile(entry, n == safe, onFocus = { index = n }) { if (n == safe) open(entry) else index = n }
                }
            }
            Column(Modifier.padding(horizontal = 40.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                AnimatedContent(
                    current,
                    transitionSpec = { (fadeIn(tween(300)) + slideInVertically(tween(300)) { it / 6 }) togetherWith fadeOut(tween(120)) },
                    label = "facts",
                ) { shown ->
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text(shown.title, fontSize = 40.sp, lineHeight = 46.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Row(horizontalArrangement = Arrangement.spacedBy(40.dp)) {
                            Fact("Source", Sources.named(shown.source)?.name?.lowercase()?.replaceFirstChar { it.titlecase() } ?: Suwayomi.label(shown.source).ifEmpty { "Phone only" })
                            Fact("Chapters read", shown.read.size.toString())
                            Fact("Last read", ago(shown.lastReadAt))
                            if (shown.genres.isNotEmpty()) Fact("Genres", shown.genres.take(3).joinToString(" · "))
                        }
                    }
                }
            }
        }
        Row(
            Modifier.align(Alignment.BottomStart).padding(horizontal = 40.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(22.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Hint("← →", "Browse")
            Hint("Enter", if (current.lastReadAt > 0) "Continue" else "Open")
            Hint("F11", "Maximise")
        }
    }
}

@Composable
private fun Fact(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Hint(key: String, what: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            key, style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Color.White.copy(alpha = 0.16f)).padding(horizontal = 8.dp, vertical = 3.dp),
        )
        Text(what, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** One cover in the row: the focused one is larger, lifted and outlined in the accent. */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun Tile(entry: Entry, focused: Boolean, onFocus: () -> Unit, onClick: () -> Unit) {
    val scale by animateFloatAsState(if (focused) 1f else 0.78f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow), label = "scale")
    val glow by animateFloatAsState(if (focused) 1f else 0f, tween(250), label = "glow")
    Box(
        Modifier.width(190.dp).fillMaxHeight(0.95f)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .shadow((18 * glow).dp, RoundedCornerShape(18.dp), ambientColor = MaterialTheme.colorScheme.primary, spotColor = MaterialTheme.colorScheme.primary)
            .clip(RoundedCornerShape(18.dp))
            .border((3 * glow).dp, MaterialTheme.colorScheme.primary.copy(alpha = glow), RoundedCornerShape(18.dp))
            .onPointerEvent(PointerEventType.Enter) { onFocus() }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
    ) {
        Picture(entry.cover, entry.source, Modifier.fillMaxSize())
        if (!focused) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f)))
    }
}

package app.tachiredo.desktop

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** How many of the given read times fell on each of the last [days] days, oldest first. */
internal fun readsPerDay(times: List<Long>, today: LocalDate, days: Int, zone: ZoneId): List<Int> {
    val counts = times.filter { it > 0 }.groupingBy { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }.eachCount()
    return (days - 1 downTo 0).map { counts[today.minusDays(it.toLong())] ?: 0 }
}

internal class BentoActions(
    val go: (Page) -> Unit,
    val open: (Entry) -> Unit,
    val fullscreen: () -> Unit,
    val phone: () -> Unit,
    val pull: () -> Unit,
    val push: () -> Unit,
)

/** Asks for another picture for a title whose cover would not load. */
internal val LocalMendCover = staticCompositionLocalOf<(Entry) -> Unit> { {} }

/** Home in the Paper look: one big cover in the middle, a column of white cards on each side. */
@Composable
internal fun Bento(items: List<Entry>, library: List<Entry>, message: String?, act: BentoActions, modifier: Modifier = Modifier) {
    var index by remember { mutableStateOf(0) }
    fun at(n: Int): Entry? = if (items.isEmpty()) null else items[Math.floorMod(index + n, items.size)]
    val current = at(0)
    val ink = MaterialTheme.colorScheme.onSurface
    val soft = MaterialTheme.colorScheme.onSurfaceVariant
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val left = maxWidth >= 980.dp
        val right = maxWidth >= 1180.dp
        // Side columns grow with the window, or a tall window squeezes their covers into slivers
        val side = (maxWidth * 0.21f).coerceIn(250.dp, 380.dp)
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (left) Column(Modifier.width(side).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Panel(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.MenuBook, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                        Text("TachiRedo", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = ink)
                    }
                    (at(1) ?: current)?.let { e ->
                        Text(e.title, style = MaterialTheme.typography.titleMedium, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        CoverCard(e, Modifier.weight(1f, fill = false).aspectRatio(0.55f)) { act.open(e) }
                        Text(e.genres.take(3).joinToString(" · ").ifEmpty { "In your library" }, style = MaterialTheme.typography.bodySmall, color = soft, maxLines = 2)
                        Text(chaptersRead(e), style = MaterialTheme.typography.labelLarge, color = ink)
                    }
                }
                Panel {
                    Text("Library", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = ink)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Column(Modifier.weight(1f)) {
                            Text(if (library.size == 1) "Title" else "Titles", style = MaterialTheme.typography.bodySmall, color = soft)
                            Text("${library.size}", fontSize = 38.sp, lineHeight = 42.sp, fontWeight = FontWeight.SemiBold, color = ink)
                        }
                        Round(Icons.Rounded.LibraryBooks, "Open library", red = true) { act.go(Page.Library) }
                    }
                }
            }
            Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(34.dp)).background(MaterialTheme.colorScheme.surface)) {
                if (current != null) {
                    Crossfade(current, animationSpec = tween(500), label = "cover") {
                        val mend = LocalMendCover.current
                        NoCover(it.title)
                        Picture(it.cover, it.source, Modifier.fillMaxSize(), onDead = { mend(it) })
                    }
                    Row(
                        Modifier.align(Alignment.BottomCenter).padding(18.dp).fillMaxWidth().clip(CircleShape)
                            .background(Color.White).padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.primary).clickable { act.open(current) }
                                .padding(horizontal = 22.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(20.dp))
                            Text(if (current.lastReadAt > 0) "Continue" else "Open", color = Color.White, fontWeight = FontWeight.SemiBold)
                        }
                        Text(current.title, Modifier.weight(1f), color = ink, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (items.size > 1) {
                            Round(Icons.AutoMirrored.Rounded.ArrowBack, "Previous title") { index-- }
                            Round(Icons.AutoMirrored.Rounded.ArrowForward, "Next title") { index++ }
                        }
                    }
                } else {
                    Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Your library is empty", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = ink)
                        Text("Sync with your phone, or find something in Explore.", color = soft)
                    }
                }
                Row(
                    Modifier.align(Alignment.TopCenter).padding(16.dp).clip(CircleShape).background(Color.White).padding(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    tabs.filter { (target, _, _) ->
                        !(target == Page.Updates && Options["hide_updates", "off"] == "on") && !(target == Page.History && Options["hide_history", "off"] == "on")
                    }.forEach { (target, icon, name) ->
                        Tip(name) {
                            Box(
                                Modifier.size(42.dp).clip(CircleShape)
                                    .background(if (target == Page.Home) MaterialTheme.colorScheme.surfaceContainer else Color.Transparent)
                                    .clickable { if (target != Page.Home) act.go(target) },
                                Alignment.Center,
                            ) { Icon(icon, name, Modifier.size(20.dp), tint = ink) }
                        }
                    }
                    Tip("Maximise (F11)") {
                        Box(Modifier.size(42.dp).clip(CircleShape).clickable(onClick = act.fullscreen), Alignment.Center) {
                            Icon(Icons.Rounded.Fullscreen, "Full screen", Modifier.size(22.dp), tint = ink)
                        }
                    }
                }
            }
            if (right) Panel(Modifier.width(side).fillMaxHeight()) {
                Text("Your reading", fontSize = 30.sp, lineHeight = 34.sp, fontWeight = FontWeight.ExtraBold, color = ink)
                val days = readsPerDay(library.map { it.lastReadAt }, LocalDate.now(), 14, ZoneId.systemDefault())
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${days.sum()}", fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                    Text("titles read in 14 days", style = MaterialTheme.typography.bodySmall, color = soft)
                }
                Line(days, Modifier.fillMaxWidth().height(92.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("2 weeks ago", style = MaterialTheme.typography.bodySmall, color = soft)
                    Text("Today", style = MaterialTheme.typography.bodySmall, color = soft)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Round(Icons.Rounded.PhoneAndroid, "Sync with phone", onClick = act.phone)
                    Round(Icons.Rounded.CloudDownload, "Pull", onClick = act.pull)
                    Round(Icons.Rounded.CloudUpload, "Push", onClick = act.push)
                }
                message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = ink, maxLines = 3, overflow = TextOverflow.Ellipsis) }
                val next = at(2)
                if (next != null) {
                    CoverCard(next, Modifier.weight(1f, fill = false).aspectRatio(0.55f)) { act.open(next) }
                    Text(next.title, style = MaterialTheme.typography.titleMedium, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(chaptersRead(next), style = MaterialTheme.typography.bodySmall, color = soft)
                } else Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** Every page but Home and the reader sits on a white sheet; the narrow ones get a cover beside them when there is room. */
@Composable
internal fun PaperFrame(page: Page, store: Store, open: (Entry) -> Unit, content: @Composable () -> Unit) {
    if (!Accent.paper || page is Page.Reader || page == Page.Home) return content()
    val narrow = when (page) {
        Page.Updates, Page.History, Page.Downloads, Page.Extras, Page.Doctor, Page.Duplicates, Page.Log, Page.Settings -> true
        else -> false
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val art = if (narrow && maxWidth >= 1180.dp) {
            Vault.visible(store.entries).filter { it.saved || it.lastReadAt > 0 }.maxByOrNull { it.lastReadAt }
        } else {
            null
        }
        Row(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(34.dp)).background(MaterialTheme.colorScheme.surface)) { content() }
            if (art != null) {
                Box(Modifier.width(330.dp).fillMaxHeight().clip(RoundedCornerShape(34.dp)).clickable { open(art) }) {
                    Picture(art.cover, art.source, Modifier.fillMaxSize())
                    Row(
                        Modifier.align(Alignment.BottomCenter).padding(14.dp).fillMaxWidth().clip(CircleShape).background(Color.White).padding(7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), Alignment.Center) {
                            Icon(Icons.Rounded.PlayArrow, "Open ${art.title}", tint = Color.White)
                        }
                        Text(art.title, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

private fun chaptersRead(e: Entry) = if (e.read.size == 1) "1 chapter read" else "${e.read.size} chapters read"

@Composable
private fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(34.dp)).background(MaterialTheme.colorScheme.surface).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

/** Under every Home cover, so that a title without a picture is not a blank sheet. */
@Composable
private fun NoCover(title: String) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer).padding(20.dp), Alignment.Center) {
        Text(title, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
}

@Composable
private fun CoverCard(entry: Entry, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.clip(RoundedCornerShape(28.dp)).clickable(onClick = onClick)) {
        val mend = LocalMendCover.current
        NoCover(entry.title)
        Picture(entry.cover, entry.source, Modifier.fillMaxSize(), onDead = { mend(entry) })
        Box(
            Modifier.align(Alignment.TopEnd).padding(10.dp).size(42.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
            Alignment.Center,
        ) { Icon(Icons.Rounded.PlayArrow, "Open ${entry.title}", tint = Color.White) }
    }
}

@Composable
private fun Round(icon: ImageVector, name: String, red: Boolean = false, onClick: () -> Unit) {
    Tip(name) {
        Box(
            Modifier.size(48.dp).clip(CircleShape)
                .background(if (red) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer)
                .clickable(onClick = onClick),
            Alignment.Center,
        ) { Icon(icon, name, Modifier.size(21.dp), tint = if (red) Color.White else MaterialTheme.colorScheme.onSurface) }
    }
}

@Composable
private fun Line(values: List<Int>, modifier: Modifier) {
    val red = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier) {
        val inset = 4.dp.toPx()
        val top = (values.maxOrNull() ?: 0).coerceAtLeast(1)
        val h = size.height - inset * 2
        drawLine(grid, Offset(0f, size.height - inset), Offset(size.width, size.height - inset), 1.dp.toPx())
        val path = Path()
        values.forEachIndexed { i, v ->
            val x = inset + (size.width - inset * 2) * i / (values.size - 1).coerceAtLeast(1)
            val y = inset + h - h * v / top
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, red, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

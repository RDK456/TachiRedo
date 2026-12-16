package app.tachiredo.desktop

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp

/** The phone home screen's catalogue sections: search, fan picks, rising and recently completed. */
internal fun LazyListScope.discoverHome(data: DiscoverData?, go: (Page) -> Unit) {
    fun feed(feed: Feed) {
        DiscoverNav.feed = feed.copy(officialOnly = Options["home_official", "off"] == "on")
        go(Page.Discover)
    }
    fun series(id: Long) {
        DiscoverNav.series = id
        go(Page.Discover)
    }
    item(key = "discover-search") {
        var text by remember { mutableStateOf("") }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                text, { text = it },
                placeholder = { Text("Search Discover") },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                singleLine = true,
                shape = RoundedCornerShape(50),
                modifier = Modifier.weight(1f).onPreviewKeyEvent {
                    (it.key == Key.Enter && it.type == KeyEventType.KeyDown && text.isNotBlank()).also { enter -> if (enter) feed(Feed(query = text.trim())) }
                },
            )
            Text("Official EN", style = MaterialTheme.typography.labelLarge)
            Switch(Options["home_official", "off"] == "on", { Options.set("home_official", if (it) "on" else "off") })
        }
    }
    if (data == null) return
    val official = Options["home_official", "off"] == "on"
    val hidden = DiscoverStore.library.hidden.toSet()
    fun pick(feed: Feed) = CatalogQuery.apply(data.series, feed.copy(officialOnly = official), data.growth, hidden)
    fun row(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, target: Feed) {
        item(key = "discover-$title") {
            val found = remember(data, official, hidden) { pick(target).take(20) }
            if (found.isNotEmpty()) {
                Shelf(icon, title, action = { TextButton({ feed(target) }) { Text("Show all") } }) {
                    items(found, key = { it.id }) { Box(Modifier.width(170.dp)) { Poster(it) { series(it.id) } } }
                }
            }
        }
    }
    row(Icons.Rounded.LocalFireDepartment, "Top fan picks this year", Feed(fromYear = data.date.take(4).toIntOrNull()))
    item(key = "discover-rising") {
        val top = remember(data, official, hidden) { pick(Feed(sort = Sort.RISING)).firstOrNull() }
        if (top != null) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Section(Icons.Rounded.TrendingUp, "Rising") { TextButton({ feed(Feed(sort = Sort.RISING)) }) { Text("Show all") } }
                Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Box(Modifier.height(300.dp).aspectRatio(2f / 3f)) { Poster(top) { series(top.id) } }
                        Column(Modifier.weight(1f).height(300.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Band.entries.filter { it != Band.ALL }.forEach { band -> BandRow(band) { feed(Feed(band = band, sort = Sort.RISING)) } }
                        }
                    }
                }
            }
        }
    }
    val completed = data.series.firstNotNullOfOrNull { s -> s.status?.takeIf { it.equals("completed", ignoreCase = true) } }
    if (completed != null) row(Icons.Rounded.CheckCircle, "Recently completed", Feed(sort = Sort.LATEST, status = completed))
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.BandRow(band: Band, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().weight(1f),
    ) {
        Row(Modifier.clickable(onClick = onClick).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(band.label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Icon(Icons.Rounded.ChevronRight, null)
        }
    }
}

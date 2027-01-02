package app.tachiredo.desktop

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import app.tachiredo.shared.Charts
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** One kind (manga, manhwa or manhua) with its own trending, popular, completed… charts. A click searches the sources. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun ChartShelf(kind: Charts.Kind, search: (String) -> Unit) {
    var shelf by rememberSaveable { mutableStateOf(Charts.Shelf.TRENDING) }
    var attempt by remember { mutableIntStateOf(0) }
    androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Section(Icons.Rounded.Explore, kind.label)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Charts.Shelf.entries.forEach { FilterChip(it == shelf, { shelf = it }, { Text(it.label) }) }
        }
        key(shelf, attempt) {
            // null while it loads, empty when it could not be fetched
            val found by produceState<List<Charts.Title>?>(null) {
                withContext(Dispatchers.IO) {
                    val dir = File(Store.dataDir(), "charts")
                    val kept = Charts.kept(dir, kind, shelf)
                    if (kept.isNotEmpty()) value = kept
                    if (kept.isEmpty() || !Charts.isFresh(dir, kind, shelf)) {
                        value = try { Charts.fetch(Sources.httpClient, dir, kind, shelf).ifEmpty { kept } } catch (e: IOException) { kept }
                    }
                }
            }
            val titles = found
            if (titles.isNullOrEmpty()) {
                // As tall as the covers, so the page does not jump when they arrive
                Box(Modifier.height(220.dp).width(150.dp), Alignment.Center) {
                    if (titles == null) CircularProgressIndicator() else TextButton({ attempt++ }) { Text("Could not load. Retry") }
                }
            } else {
                Covers {
                    items(titles, key = { it.cover }) { title ->
                        Tip(title.name) {
                            AsyncImage(
                                title.cover, title.name,
                                Modifier.width(150.dp).height(220.dp).clip(RoundedCornerShape(14.dp)).clickable { search(title.name) },
                                contentScale = ContentScale.Crop,
                            )
                        }
                    }
                }
            }
        }
    }
}

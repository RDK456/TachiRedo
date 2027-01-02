package app.tachiredo.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.tachiredo.discover.PosterCard
import app.tachiredo.shared.Charts
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.ui.browse.source.globalsearch.GlobalSearchScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File
import java.io.IOException

/** Manga, manhwa and manhua, each with its own trending, popular, completed… charts. A tap searches the sources. */
@Composable
fun ChartRows() {
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Charts.Kind.entries.forEach { ChartRow(it) }
    }
}

@Composable
private fun ChartRow(kind: Charts.Kind) {
    val navigator = LocalNavigator.currentOrThrow
    val context = LocalContext.current
    var shelf by rememberSaveable { mutableStateOf(Charts.Shelf.TRENDING) }
    var attempt by remember { mutableIntStateOf(0) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(kind.label, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 16.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(Charts.Shelf.entries, key = { it.name }) { FilterChip(it == shelf, { shelf = it }, { Text(it.label) }) }
        }
        key(shelf, attempt) {
            // null while it loads, empty when it could not be fetched
            val found by produceState<List<Charts.Title>?>(null) {
                withContext(Dispatchers.IO) {
                    val dir = File(context.cacheDir, "charts")
                    val kept = Charts.kept(dir, kind, shelf)
                    if (kept.isNotEmpty()) value = kept
                    if (kept.isEmpty() || !Charts.isFresh(dir, kind, shelf)) {
                        value = try {
                            Charts.fetch(Injekt.get<NetworkHelper>().client, dir, kind, shelf).ifEmpty { kept }
                        } catch (e: IOException) {
                            kept
                        }
                    }
                }
            }
            val titles = found
            if (titles.isNullOrEmpty()) {
                // As tall as the covers, so the page does not jump when they arrive
                Box(Modifier.fillMaxWidth().height(180.dp), Alignment.Center) {
                    if (titles == null) {
                        CircularProgressIndicator()
                    } else {
                        TextButton(onClick = { attempt++ }) { Text(stringResource(MR.strings.action_retry)) }
                    }
                }
            } else {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(titles, key = { it.cover }) { PosterCard(it.cover, it.name, Modifier.width(120.dp)) { navigator.push(GlobalSearchScreen(it.name)) } }
                }
            }
        }
    }
}

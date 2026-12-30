package app.tachiredo.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tachiredo.discover.PosterCard
import app.tachiredo.explore.TasteRanking
import app.tachiredo.shared.Kitsu
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.ui.browse.source.globalsearch.GlobalSearchScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tachiyomi.domain.manga.interactor.GetFavorites
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.IOException

/** A row each of popular manga, manhwa and manhua, leaning to the library's main genre. A tap searches the sources. */
@Composable
fun PopularRows() {
    val navigator = LocalNavigator.currentOrThrow
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Kitsu.KINDS.forEach { kind ->
            val found by produceState<List<Kitsu.Title>>(emptyList(), kind) {
                value = withContext(Dispatchers.IO) {
                    val library = Injekt.get<GetFavorites>().await()
                    val genre = TasteRanking.taste(library.map { it.genre.orEmpty() }, limit = 1).keys.firstOrNull()
                    try {
                        Kitsu.popular(Injekt.get<NetworkHelper>().client, kind, genre)
                    } catch (e: IOException) {
                        emptyList()
                    } catch (e: IllegalArgumentException) {
                        emptyList()
                    }
                }
            }
            if (found.isEmpty()) return@forEach
            val title = when (kind) {
                "manhwa" -> KMR.strings.tachiredo_popular_manhwa
                "manhua" -> KMR.strings.tachiredo_popular_manhua
                else -> KMR.strings.tachiredo_popular_manga
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 16.dp))
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(found, key = { it.cover }) { PosterCard(it.cover, it.name, Modifier.width(120.dp)) { navigator.push(GlobalSearchScreen(it.name)) } }
                }
            }
        }
    }
}

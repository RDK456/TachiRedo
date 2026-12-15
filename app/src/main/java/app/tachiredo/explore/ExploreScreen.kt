package app.tachiredo.explore

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.tachiredo.bookmark.PageBookmarksScreen
import app.tachiredo.discover.DiscoverScreen
import app.tachiredo.discover.PosterCard
import app.tachiredo.erase.HiddenImagesScreen
import app.tachiredo.reader.VoicesScreen
import cafe.adriel.voyager.core.model.StateScreenModel
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.ui.browse.source.browse.BrowseSourceScreen
import eu.kanade.tachiyomi.ui.download.DownloadQueueScreen
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.domain.manga.interactor.GetFavorites
import tachiyomi.domain.manga.model.Manga
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.source.local.LocalSource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import androidx.compose.runtime.collectAsState as collectFlow

class ExploreScreenModel : StateScreenModel<ExploreScreenModel.State>(State()) {

    data class State(val loading: Boolean = true, val suggestions: List<Manga> = emptyList())

    init {
        refresh()
    }

    fun refresh() {
        mutableState.update { it.copy(loading = true) }
        screenModelScope.launchIO {
            val found = runCatching { Suggestions.load() }.getOrDefault(emptyList())
            mutableState.update { State(loading = false, suggestions = found) }
        }
    }
}

/** Kotatsu-Redo's Explore: ways into what is on the device, and titles picked from the reader's own taste. */
class ExploreScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val model = rememberScreenModel { ExploreScreenModel() }
        val state by model.state.collectFlow()
        var settings by remember { mutableStateOf(false) }
        if (settings) {
            SuggestionSettings {
                settings = false
                model.refresh()
            }
        }

        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(KMR.strings.tachiredo_explore_title),
                    navigateUp = navigator::pop,
                    actions = {
                        IconButton(onClick = { settings = true }) {
                            Icon(Icons.Outlined.Tune, stringResource(KMR.strings.tachiredo_customise))
                        }
                        IconButton(onClick = model::refresh) {
                            Icon(Icons.Outlined.Refresh, stringResource(MR.strings.action_retry))
                        }
                    },
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { padding ->
            val top = PaddingValues(
                start = 12.dp,
                end = 12.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 8.dp,
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Shortcut(stringResource(KMR.strings.tachiredo_random)) {
                                model.screenModelScope.launch {
                                    val pick = Injekt.get<GetFavorites>().await().randomOrNull()
                                    if (pick == null) {
                                        context.toast(KMR.strings.tachiredo_library_empty)
                                    } else {
                                        navigator.push(MangaScreen(pick.id))
                                    }
                                }
                            }
                            Shortcut(stringResource(KMR.strings.tachiredo_local)) {
                                navigator.push(BrowseSourceScreen(LocalSource.ID, null))
                            }
                            Shortcut(stringResource(KMR.strings.tachiredo_page_bookmarks)) {
                                navigator.push(PageBookmarksScreen())
                            }
                            Shortcut(stringResource(KMR.strings.tachiredo_hidden_images)) {
                                navigator.push(HiddenImagesScreen())
                            }
                            Shortcut(stringResource(KMR.strings.tachiredo_voices)) {
                                navigator.push(VoicesScreen())
                            }
                            Shortcut(stringResource(MR.strings.label_download_queue)) {
                                navigator.push(DownloadQueueScreen)
                            }
                            Shortcut(stringResource(KMR.strings.tachiredo_discover)) {
                                navigator.push(DiscoverScreen())
                            }
                        }
                        Text(
                            stringResource(KMR.strings.tachiredo_suggestions),
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(top = 12.dp),
                        )
                        if (state.loading) {
                            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        } else if (state.suggestions.isEmpty()) {
                            Text(stringResource(KMR.strings.tachiredo_suggestions_empty))
                        }
                    }
                }
                items(state.suggestions, key = { it.id }) { manga ->
                    PosterCard(manga, manga.title) { navigator.push(MangaScreen(manga.id, true)) }
                }
            }
        }
    }

    /** Which genres never to suggest, and whether to be told of one title a day. */
    @Composable
    private fun SuggestionSettings(onDismiss: () -> Unit) {
        val context = LocalContext.current
        val preferences = remember { Injekt.get<SourcePreferences>() }
        var excluded by remember { mutableStateOf(preferences.suggestionExcluded.get()) }
        var notify by remember { mutableStateOf(preferences.suggestionNotifications.get()) }
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(KMR.strings.tachiredo_suggestions)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = excluded,
                        onValueChange = { excluded = it },
                        label = { Text(stringResource(KMR.strings.tachiredo_suggestions_exclude)) },
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(KMR.strings.tachiredo_suggestions_notify), Modifier.weight(1f))
                        Switch(checked = notify, onCheckedChange = { notify = it })
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        preferences.suggestionExcluded.set(excluded)
                        preferences.suggestionNotifications.set(notify)
                        SuggestionJob.schedule(context, notify)
                        onDismiss()
                    },
                ) { Text(stringResource(MR.strings.action_ok)) }
            },
        )
    }

    @Composable
    private fun Shortcut(label: String, onClick: () -> Unit) {
        AssistChip(onClick = onClick, label = { Text(label) })
    }
}

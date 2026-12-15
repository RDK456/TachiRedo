package app.tachiredo.doctor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.tachiredo.track.ListTracker
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.data.track.Tracker
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.util.system.toast
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.lang.withUIContext
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlin.coroutines.cancellation.CancellationException

/** The titles on the signed-in services' lists that the library lacks, to pick from and add. */
class TrackerImportScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        var excluded by remember { mutableStateOf(emptySet<String>()) }
        val titles by produceState<List<String>?>(null) {
            value = withIOContext {
                val have = LibraryDoctor().library().map { Replacement.key(it.ogTitle) }.toSet()
                Injekt.get<TrackerManager>().loggedInTrackers().filterIsInstance<ListTracker>()
                    .flatMap { tracker ->
                        try {
                            tracker.libraryTitles()
                        } catch (e: Exception) {
                            if (e is CancellationException) throw e
                            val name = (tracker as Tracker).name
                            withUIContext {
                                context.toast(context.stringResource(KMR.strings.tachiredo_import_failed, name))
                            }
                            emptyList()
                        }
                    }
                    .distinctBy(Replacement::key)
                    .filter { Replacement.key(it) !in have }
                    .sorted()
            }
        }

        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(KMR.strings.tachiredo_import),
                    navigateUp = navigator::pop,
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { padding ->
            LazyColumn(contentPadding = padding) {
                val found = titles
                if (found == null) {
                    item { CircularProgressIndicator(Modifier.padding(16.dp)) }
                    return@LazyColumn
                }
                item {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            stringResource(
                                if (found.isEmpty()) {
                                    KMR.strings.tachiredo_import_nothing
                                } else {
                                    KMR.strings.tachiredo_import_about
                                },
                            ),
                        )
                        if (found.isNotEmpty()) {
                            val chosen = found.filter { it !in excluded }
                            Button(
                                enabled = chosen.isNotEmpty(),
                                onClick = {
                                    LibraryTools.start(context, LibraryTools.Action.IMPORT, titles = chosen)
                                    navigator.pop()
                                },
                            ) { Text(stringResource(KMR.strings.tachiredo_import_add, chosen.size)) }
                        }
                    }
                }
                items(found) { title ->
                    val toggle = { excluded = if (title in excluded) excluded - title else excluded + title }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = toggle)
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(title, modifier = Modifier.weight(1f))
                        Checkbox(checked = title !in excluded, onCheckedChange = { toggle() })
                    }
                }
            }
        }
    }
}

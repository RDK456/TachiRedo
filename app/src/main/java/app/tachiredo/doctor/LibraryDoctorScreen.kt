package app.tachiredo.doctor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import dev.icerock.moko.resources.StringResource
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.manga.components.MangaCover
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.ui.browse.source.globalsearch.GlobalSearchScreen
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import eu.kanade.tachiyomi.util.system.isOnline
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.launch
import mihon.feature.migration.config.MigrationConfigScreen
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import androidx.compose.runtime.collectAsState as collectFlow

/** Scan the library for entries that no longer work, then move them to a source that does. */
class LibraryDoctorScreen(
    /** Selected entries; empty for the whole library; null to show whatever the last run was about. */
    private val chosen: List<Long>? = emptyList(),
) : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val job by LibraryTools.state.collectFlow()
        val ids = chosen?.toSet() ?: job.ids
        // Another selection's results are not this one's: start afresh, unless a run is still going
        val state = if (job.working || job.ids == ids) job else LibraryTools.State(ids = ids)
        var confirm by remember { mutableStateOf(false) }

        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(state.title),
                    navigateUp = navigator::pop,
                    scrollBehavior = scrollBehavior,
                    actions = {
                        IconButton(onClick = { navigator.push(app.tachiredo.doctor.ActivityLogScreen()) }) {
                            Icon(Icons.Outlined.History, stringResource(KMR.strings.tachiredo_log))
                        }
                        if (!state.working && state.phase != LibraryTools.Phase.START) {
                            IconButton(onClick = LibraryTools::reset) {
                                Icon(Icons.Outlined.Refresh, stringResource(KMR.strings.tachiredo_again))
                            }
                        }
                    },
                )
            },
            bottomBar = {
                if (state.phase == LibraryTools.Phase.REPORT && state.broken.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            modifier = Modifier.weight(1f),
                            onClick = { navigator.push(MigrationConfigScreen(state.broken.map { it.manga.id })) },
                        ) { Text(stringResource(KMR.strings.tachiredo_doctor_choose)) }
                        Button(
                            modifier = Modifier.weight(1f),
                            onClick = { confirm = true },
                            enabled = state.approved.isNotEmpty(),
                        ) { Text(stringResource(KMR.strings.tachiredo_doctor_fix, state.approved.size)) }
                    }
                }
            },
        ) { padding ->
            LazyColumn(
                contentPadding = padding,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        when {
                            state.phase == LibraryTools.Phase.START -> Choices(ids)
                            state.working -> Progress(state)
                            else -> Summary(state)
                        }
                    }
                }
                if (state.phase == LibraryTools.Phase.REPORT || state.phase == LibraryTools.Phase.DONE) {
                    items(state.broken, key = { it.manga.id }) { entry ->
                        val id = entry.manga.id
                        val proposal = state.proposals[id]
                        val problem = stringResource(
                            when (entry.health) {
                                Health.NO_SOURCE -> KMR.strings.tachiredo_doctor_no_source
                                Health.NO_COVER -> KMR.strings.tachiredo_doctor_no_cover
                                else -> KMR.strings.tachiredo_doctor_not_loading
                            },
                        )
                        val fix = when {
                            proposal == null -> stringResource(KMR.strings.tachiredo_doctor_none)
                            proposal.chapters == null ->
                                stringResource(KMR.strings.tachiredo_doctor_cover_from, proposal.source)
                            else -> stringResource(
                                KMR.strings.tachiredo_doctor_move_to,
                                proposal.source,
                                proposal.chapters,
                            )
                        }
                        Record(
                            cover = entry.manga,
                            title = entry.manga.title,
                            problem = problem.takeIf { id !in state.fixed },
                            detail = if (id in state.fixed) "✓ $fix" else fix,
                            good = id in state.fixed || proposal != null,
                            ticked = (id !in state.excluded).takeIf {
                                proposal != null && state.phase == LibraryTools.Phase.REPORT
                            },
                            onTick = { LibraryTools.toggle(id) },
                            onSkip = {
                                ScanSkip.add(listOf(entry.manga))
                                LibraryTools.skip(id)
                            }.takeIf { state.phase == LibraryTools.Phase.REPORT },
                        ) { navigator.push(MangaScreen(id)) }
                    }
                }
                if (state.phase == LibraryTools.Phase.TRACKED) {
                    items(state.untracked, key = { it.id }) { manga ->
                        Record(
                            cover = manga,
                            title = manga.title,
                            detail = stringResource(KMR.strings.tachiredo_track_not_found),
                            good = false,
                        ) { navigator.push(MangaScreen(manga.id)) }
                    }
                }
                if (state.phase == LibraryTools.Phase.IMPORTED) {
                    items(state.missing) { title ->
                        Record(
                            title = title,
                            detail = stringResource(KMR.strings.tachiredo_import_missing),
                            good = false,
                        ) { navigator.push(GlobalSearchScreen(title)) }
                    }
                    items(state.imported, key = { it.id }) { manga ->
                        Record(cover = manga, title = manga.title, detail = "✓", good = true) {
                            navigator.push(MangaScreen(manga.id))
                        }
                    }
                }
            }
        }

        if (confirm) {
            AlertDialog(
                onDismissRequest = { confirm = false },
                title = { Text(stringResource(KMR.strings.tachiredo_doctor_fix, state.approved.size)) },
                text = { Text(stringResource(KMR.strings.tachiredo_doctor_confirm)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            confirm = false
                            LibraryTools.start(context, LibraryTools.Action.FIX, ids)
                        },
                    ) { Text(stringResource(MR.strings.action_ok)) }
                },
                dismissButton = {
                    TextButton(onClick = { confirm = false }) { Text(stringResource(MR.strings.action_cancel)) }
                },
            )
        }
    }

    /** What can be done, one card for each. */
    @Composable
    private fun Choices(ids: Set<Long>) {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        fun run(action: LibraryTools.Action) {
            when {
                !context.isOnline() -> context.toast(MR.strings.exception_offline)
                action == LibraryTools.Action.TRACK && Injekt.get<TrackerManager>().loggedInTrackers().isEmpty() ->
                    context.toast(KMR.strings.tachiredo_track_all_no_service)
                else -> LibraryTools.start(context, action, ids)
            }
        }
        if (ids.isNotEmpty()) {
            Text(
                stringResource(KMR.strings.tachiredo_doctor_selected, ids.size),
                style = MaterialTheme.typography.titleMedium,
            )
        }
        Choice(Icons.Outlined.Build, KMR.strings.tachiredo_tools_scan, KMR.strings.tachiredo_doctor_about) {
            Button(onClick = { run(LibraryTools.Action.SCAN) }) {
                Text(
                    stringResource(
                        if (ids.isEmpty()) {
                            KMR.strings.tachiredo_doctor_scan
                        } else {
                            KMR.strings.tachiredo_scan_selected
                        },
                    ),
                )
            }
            TextButton(onClick = { run(LibraryTools.Action.FULL_SCAN) }) {
                Text(stringResource(KMR.strings.tachiredo_doctor_full))
            }
        }
        Choice(Icons.Outlined.Sync, KMR.strings.tachiredo_tools_track, KMR.strings.tachiredo_track_all_about) {
            Button(onClick = { run(LibraryTools.Action.TRACK) }) {
                Text(
                    stringResource(
                        if (ids.isEmpty()) {
                            KMR.strings.tachiredo_track_all
                        } else {
                            KMR.strings.tachiredo_track_selected
                        },
                    ),
                )
            }
        }
        val last = remember { LibraryTools.lastProblems.get().mapNotNull(String::toLongOrNull).toSet() }
        if (ids.isEmpty() && last.isNotEmpty()) {
            OutlinedButton(onClick = { LibraryTools.start(context, LibraryTools.Action.FULL_SCAN, last) }) {
                Text(stringResource(KMR.strings.tachiredo_last_problems, last.size))
            }
        }
        SkipList(ids)
        if (ids.isEmpty()) {
            Choice(Icons.Outlined.ContentCopy, KMR.strings.tachiredo_duplicates, KMR.strings.tachiredo_duplicates_about) {
                OutlinedButton(onClick = { navigator.push(DuplicatesScreen()) }) {
                    Text(stringResource(KMR.strings.tachiredo_duplicates))
                }
            }
            Choice(Icons.Outlined.Download, KMR.strings.tachiredo_import, KMR.strings.tachiredo_import_about) {
                OutlinedButton(onClick = { navigator.push(TrackerImportScreen()) }) {
                    Text(stringResource(KMR.strings.tachiredo_import))
                }
            }
        }
    }

    /** Leaves the selected titles out of scans, and lets earlier ones back in. */
    @Composable
    private fun SkipList(ids: Set<Long>) {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val skip by remember { ScanSkip.entries.changes() }.collectFlow(ScanSkip.entries.get())
        var open by remember { mutableStateOf(false) }
        var titles by remember { mutableStateOf(emptyList<Manga>()) }
        LaunchedEffect(skip) { titles = LibraryDoctor().library().filter { ScanSkip.key(it) in skip } }
        if (ids.isNotEmpty()) {
            OutlinedButton(
                onClick = {
                    scope.launch {
                        ScanSkip.add(LibraryDoctor().library().filter { it.id in ids })
                        context.toast(KMR.strings.tachiredo_skip_done)
                    }
                },
            ) { Text(stringResource(KMR.strings.tachiredo_skip)) }
        }
        if (titles.isEmpty()) return
        TextButton(onClick = { open = true }) { Text(stringResource(KMR.strings.tachiredo_skip_list, titles.size)) }
        if (!open) return
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(stringResource(KMR.strings.tachiredo_skip_list, titles.size)) },
            text = {
                LazyColumn {
                    items(titles, key = { it.id }) { manga ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(manga.title, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            TextButton(onClick = { ScanSkip.entries.set(ScanSkip.entries.get() - ScanSkip.key(manga)) }) {
                                Text(stringResource(KMR.strings.tachiredo_skip_undo))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { open = false }) { Text(stringResource(MR.strings.action_ok)) }
            },
        )
    }

    @Composable
    private fun Choice(
        icon: ImageVector,
        title: StringResource,
        about: StringResource,
        buttons: @Composable () -> Unit,
    ) {
        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        stringResource(title),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 12.dp),
                    )
                }
                Text(
                    stringResource(about),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                buttons()
            }
        }
    }

    /** How far the run is, and which entries it is on. */
    @Composable
    private fun Progress(state: LibraryTools.State) {
        val context = LocalContext.current
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("${state.done} / ${state.total}", style = MaterialTheme.typography.headlineMedium)
                LinearProgressIndicator(
                    progress = { state.done.toFloat() / state.total.coerceAtLeast(1) },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (state.searching.isNotEmpty()) {
                    Text(stringResource(KMR.strings.tachiredo_searching, state.searching), style = MaterialTheme.typography.labelMedium)
                }
                state.active.forEach { title ->
                    Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(
                    stringResource(KMR.strings.tachiredo_doctor_wait),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(onClick = { LibraryTools.finishNow(context) }) {
                    Text(stringResource(KMR.strings.tachiredo_stop_keep))
                }
            }
        }
    }

    /** The run in numbers. */
    @Composable
    private fun Summary(state: LibraryTools.State) {
        val numbers = when (state.phase) {
            LibraryTools.Phase.TRACKED -> listOf(
                KMR.strings.tachiredo_stat_entries to state.total,
                KMR.strings.tachiredo_stat_added to state.tracked,
                KMR.strings.tachiredo_stat_incomplete to state.untracked.size,
            )
            LibraryTools.Phase.IMPORTED -> listOf(
                KMR.strings.tachiredo_stat_entries to state.total,
                KMR.strings.tachiredo_stat_added to state.imported.size,
                KMR.strings.tachiredo_stat_missing to state.missing.size,
            )
            else -> listOf(
                KMR.strings.tachiredo_stat_checked to state.checked.size,
                KMR.strings.tachiredo_stat_problems to state.broken.size,
                KMR.strings.tachiredo_stat_fixed to state.fixed.size,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            numbers.forEach { (label, number) ->
                ElevatedCard(modifier = Modifier.weight(1f)) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(number.toString(), style = MaterialTheme.typography.headlineMedium)
                        Text(stringResource(label), style = MaterialTheme.typography.labelMedium, maxLines = 2)
                    }
                }
            }
        }
        if (state.phase == LibraryTools.Phase.REPORT && state.broken.isEmpty()) {
            Text(stringResource(KMR.strings.tachiredo_all_fine), style = MaterialTheme.typography.titleMedium)
        }
    }

    /** One record: [ticked] shows a box to approve it with, null shows none. */
    @Composable
    private fun Record(
        title: String,
        detail: String,
        good: Boolean,
        cover: Manga? = null,
        problem: String? = null,
        ticked: Boolean? = null,
        onTick: () -> Unit = {},
        onSkip: (() -> Unit)? = null,
        onClick: () -> Unit,
    ) {
        OutlinedCard(onClick = onClick, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (cover != null) {
                    MangaCover.Book(data = cover.asMangaCover(), modifier = Modifier.width(48.dp))
                }
                Column(modifier = Modifier.weight(1f).padding(start = if (cover != null) 12.dp else 0.dp)) {
                    Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (problem != null) {
                        Text(
                            problem,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    Text(
                        detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (good) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    if (onSkip != null) {
                        TextButton(onClick = onSkip) { Text(stringResource(KMR.strings.tachiredo_skip)) }
                    }
                }
                if (ticked != null) Checkbox(checked = ticked, onCheckedChange = { onTick() })
            }
        }
    }
}

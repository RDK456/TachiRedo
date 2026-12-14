package app.tachiredo.doctor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.model.StateScreenModel
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.domain.track.interactor.AddTracks
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import eu.kanade.tachiyomi.util.system.isOnline
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.flow.update
import mihon.feature.migration.config.MigrationConfigScreen
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.domain.manga.interactor.GetFavorites
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.domain.track.interactor.GetTracks
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import androidx.compose.runtime.collectAsState as collectFlow

class LibraryDoctorScreenModel : StateScreenModel<LibraryDoctorScreenModel.State>(State()) {

    enum class Phase { START, SCANNING, REPORT, FIXING, DONE, TRACKING, TRACKED }

    data class State(
        val phase: Phase = Phase.START,
        val total: Int = 0,
        val done: Int = 0,
        val checked: List<Checked> = emptyList(),
        /** Entry id to the source that fixed it. */
        val fixed: Map<Long, String> = emptyMap(),
        val tracked: Int = 0,
    ) {
        val broken get() = checked.filter { it.health != Health.FINE }
    }

    private val doctor = LibraryDoctor()

    fun scan() {
        mutableState.value = State(phase = Phase.SCANNING)
        screenModelScope.launchIO {
            val library = doctor.library()
            mutableState.update { it.copy(total = library.size) }
            doctor.scan(library) { result ->
                mutableState.update { it.copy(done = it.done + 1, checked = it.checked + result) }
            }
            mutableState.update { it.copy(phase = Phase.REPORT) }
        }
    }

    /** Adds every library entry to the signed-in tracking services. */
    fun trackAll() {
        mutableState.value = State(phase = Phase.TRACKING)
        screenModelScope.launchIO {
            val library = Injekt.get<GetFavorites>().await()
            val addTracks = Injekt.get<AddTracks>()
            val sources = Injekt.get<SourceManager>()
            mutableState.update { it.copy(total = library.size) }
            library.forEach { manga ->
                val before = Injekt.get<GetTracks>().await(manga.id).size
                addTracks.bindByTitle(manga)
                // Services tied to one source find their own entry
                addTracks.bindEnhancedTrackers(manga, sources.getOrStub(manga.source))
                val added = Injekt.get<GetTracks>().await(manga.id).size - before
                mutableState.update { it.copy(done = it.done + 1, tracked = it.tracked + added) }
            }
            mutableState.update { it.copy(phase = Phase.TRACKED) }
        }
    }

    fun fix() {
        val broken = state.value.broken
        mutableState.update { it.copy(phase = Phase.FIXING, done = 0, total = broken.size) }
        screenModelScope.launchIO {
            val targets = doctor.searchSources(state.value.checked)
            broken.forEach { entry ->
                val source = if (entry.health == Health.NO_COVER) {
                    doctor.borrowCover(entry.manga, targets)
                } else {
                    doctor.replace(entry.manga, targets)
                }
                mutableState.update {
                    it.copy(
                        done = it.done + 1,
                        fixed = if (source == null) it.fixed else it.fixed + (entry.manga.id to source),
                    )
                }
            }
            mutableState.update { it.copy(phase = Phase.DONE) }
        }
    }
}

/** Scan the library for entries that no longer work, then move them to a source that does. */
class LibraryDoctorScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val model = rememberScreenModel { LibraryDoctorScreenModel() }
        val state by model.state.collectFlow()
        var confirm by remember { mutableStateOf(false) }

        // A large library takes a while, and the work stops with the app: keep the screen on meanwhile
        val view = LocalView.current
        val working = state.phase == LibraryDoctorScreenModel.Phase.SCANNING ||
            state.phase == LibraryDoctorScreenModel.Phase.FIXING ||
            state.phase == LibraryDoctorScreenModel.Phase.TRACKING
        DisposableEffect(working) {
            view.keepScreenOn = working
            onDispose { view.keepScreenOn = false }
        }

        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(KMR.strings.tachiredo_doctor),
                    navigateUp = navigator::pop,
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { padding ->
            LazyColumn(contentPadding = padding) {
                item {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        when (state.phase) {
                            LibraryDoctorScreenModel.Phase.START -> {
                                Text(stringResource(KMR.strings.tachiredo_doctor_about))
                                Button(
                                    onClick = {
                                        if (context.isOnline()) {
                                            model.scan()
                                        } else {
                                            context.toast(MR.strings.exception_offline)
                                        }
                                    },
                                ) { Text(stringResource(KMR.strings.tachiredo_doctor_scan)) }
                                Text(stringResource(KMR.strings.tachiredo_track_all_about))
                                OutlinedButton(
                                    onClick = {
                                        when {
                                            !context.isOnline() -> context.toast(MR.strings.exception_offline)
                                            Injekt.get<TrackerManager>().loggedInTrackers().isEmpty() ->
                                                context.toast(KMR.strings.tachiredo_track_all_no_service)
                                            else -> model.trackAll()
                                        }
                                    },
                                ) { Text(stringResource(KMR.strings.tachiredo_track_all)) }
                            }
                            LibraryDoctorScreenModel.Phase.SCANNING,
                            LibraryDoctorScreenModel.Phase.FIXING,
                            LibraryDoctorScreenModel.Phase.TRACKING,
                            -> {
                                Text("${state.done} / ${state.total}", style = MaterialTheme.typography.titleLarge)
                                LinearProgressIndicator(
                                    progress = { state.done.toFloat() / state.total.coerceAtLeast(1) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Text(stringResource(KMR.strings.tachiredo_doctor_wait))
                            }
                            LibraryDoctorScreenModel.Phase.TRACKED -> {
                                Text(stringResource(KMR.strings.tachiredo_track_all_done, state.tracked, state.total))
                            }
                            LibraryDoctorScreenModel.Phase.REPORT, LibraryDoctorScreenModel.Phase.DONE -> {
                                Summary(state)
                                if (state.phase == LibraryDoctorScreenModel.Phase.REPORT && state.broken.isNotEmpty()) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { confirm = true }) {
                                            Text(stringResource(KMR.strings.tachiredo_doctor_fix))
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                navigator.push(
                                                    MigrationConfigScreen(state.broken.map { it.manga.id }),
                                                )
                                            },
                                        ) { Text(stringResource(KMR.strings.tachiredo_doctor_choose)) }
                                    }
                                }
                            }
                        }
                    }
                }
                if (state.phase == LibraryDoctorScreenModel.Phase.REPORT ||
                    state.phase == LibraryDoctorScreenModel.Phase.DONE
                ) {
                    items(state.broken, key = { it.manga.id }) { entry ->
                        Entry(entry.manga, entry.health, state.fixed[entry.manga.id]) {
                            navigator.push(MangaScreen(entry.manga.id))
                        }
                    }
                }
            }
        }

        if (confirm) {
            AlertDialog(
                onDismissRequest = { confirm = false },
                title = { Text(stringResource(KMR.strings.tachiredo_doctor_fix)) },
                text = { Text(stringResource(KMR.strings.tachiredo_doctor_confirm)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            confirm = false
                            model.fix()
                        },
                    ) { Text(stringResource(MR.strings.action_ok)) }
                },
                dismissButton = {
                    TextButton(onClick = { confirm = false }) { Text(stringResource(MR.strings.action_cancel)) }
                },
            )
        }
    }

    @Composable
    private fun Summary(state: LibraryDoctorScreenModel.State) {
        Text(
            stringResource(KMR.strings.tachiredo_doctor_summary, state.checked.size, state.broken.size),
            style = MaterialTheme.typography.titleMedium,
        )
        if (state.phase == LibraryDoctorScreenModel.Phase.DONE) {
            Text(stringResource(KMR.strings.tachiredo_doctor_fixed, state.fixed.size, state.broken.size))
        }
    }

    @Composable
    private fun Entry(manga: Manga, health: Health, fixedBy: String?, onClick: () -> Unit) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Text(manga.title)
            Text(
                text = if (fixedBy != null) {
                    "✓ $fixedBy"
                } else {
                    stringResource(
                        when (health) {
                            Health.NO_SOURCE -> KMR.strings.tachiredo_doctor_no_source
                            Health.NO_COVER -> KMR.strings.tachiredo_doctor_no_cover
                            else -> KMR.strings.tachiredo_doctor_not_loading
                        },
                    )
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (fixedBy != null) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.error
                },
            )
        }
    }
}

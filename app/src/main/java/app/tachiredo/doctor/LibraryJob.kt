package app.tachiredo.doctor

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import app.tachiredo.source.skipsTracking
import eu.kanade.domain.track.interactor.AddTracks
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.core.security.SecurityPreferences
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.data.track.EnhancedTracker
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.util.system.cancelNotification
import eu.kanade.tachiyomi.util.system.notificationBuilder
import eu.kanade.tachiyomi.util.system.notify
import eu.kanade.tachiyomi.util.system.setForegroundSafely
import eu.kanade.tachiyomi.util.system.workManager
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.domain.manga.interactor.GetFavorites
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.domain.track.interactor.GetTracks
import tachiyomi.i18n.kmk.KMR
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** What the library job is doing or last found. Lives as long as the app, so the screen can be left and reopened. */
object LibraryTools {

    enum class Action { SCAN, FULL_SCAN, FIX, TRACK, IMPORT }

    enum class Phase { START, SCANNING, FINDING, REPORT, FIXING, DONE, TRACKING, TRACKED, IMPORTING, IMPORTED }

    data class State(
        val phase: Phase = Phase.START,
        /** The entries chosen for this run; empty for the whole library. */
        val ids: Set<Long> = emptySet(),
        val total: Int = 0,
        val done: Int = 0,
        val checked: List<Checked> = emptyList(),
        /** Entry id to the fix found for it. */
        val proposals: Map<Long, Proposal> = emptyMap(),
        /** Proposals the user has unticked. */
        val excluded: Set<Long> = emptySet(),
        val fixed: Set<Long> = emptySet(),
        val tracked: Int = 0,
        /** Entries no service lists under their name. */
        val untracked: List<Manga> = emptyList(),
        /** Titles from the tracking services to bring into the library. */
        val titles: List<String> = emptyList(),
        val imported: List<Manga> = emptyList(),
        /** Titles no source has. */
        val missing: List<String> = emptyList(),
        /** The source asked last. */
        val searching: String = "",
        /** Titles being worked on right now. */
        val active: List<String> = emptyList(),
    ) {
        val broken get() = checked.filter { it.health != Health.FINE }
        val approved get() = proposals.keys - excluded - fixed
        val working
            get() = phase == Phase.SCANNING || phase == Phase.FINDING || phase == Phase.FIXING ||
                phase == Phase.TRACKING || phase == Phase.IMPORTING

        /** What this run is, for the screen and the notification. */
        val title
            get() = when (phase) {
                Phase.START -> KMR.strings.tachiredo_tools
                Phase.SCANNING -> KMR.strings.tachiredo_scanning
                Phase.FINDING -> KMR.strings.tachiredo_finding
                Phase.FIXING -> KMR.strings.tachiredo_fixing
                Phase.TRACKING -> KMR.strings.tachiredo_tracking
                Phase.IMPORTING -> KMR.strings.tachiredo_importing
                Phase.REPORT, Phase.DONE -> KMR.strings.tachiredo_doctor
                Phase.TRACKED -> KMR.strings.tachiredo_tracking_done
                Phase.IMPORTED -> KMR.strings.tachiredo_import_finished
            }
    }

    /** Ids the last scan found broken: the report itself is lost if the app is closed. */
    val lastProblems
        get() = uy.kohesive.injekt.Injekt.get<tachiyomi.core.common.preference.PreferenceStore>()
            .getStringSet(tachiyomi.core.common.preference.Preference.appStateKey("tachiredo_last_problems"), emptySet())

    private val mutable = MutableStateFlow(State())
    val state = mutable.asStateFlow()

    internal fun update(change: (State) -> State) = mutable.update(change)

    fun start(context: Context, action: Action, ids: Set<Long> = emptySet(), titles: List<String> = emptyList()) {
        if (state.value.working) return
        // Said at once, so that a second tap does not start over
        mutable.value = when (action) {
            Action.SCAN, Action.FULL_SCAN -> State(Phase.SCANNING, ids)
            Action.TRACK -> State(Phase.TRACKING, ids)
            Action.IMPORT -> State(Phase.IMPORTING, titles = titles)
            Action.FIX -> state.value.copy(phase = Phase.FIXING, done = 0, total = state.value.approved.size)
        }
        val request = OneTimeWorkRequestBuilder<LibraryJob>()
            .addTag(TAG)
            .setInputData(workDataOf(KEY_ACTION to action.name))
            .build()
        context.workManager.enqueueUniqueWork(TAG, ExistingWorkPolicy.REPLACE, request)
    }

    /** Takes a title out of the report, once it has been excluded from scans. */
    fun skip(id: Long) = update { it.copy(checked = it.checked.filter { c -> c.manga.id != id }, proposals = it.proposals - id) }

    fun toggle(id: Long) = update { it.copy(excluded = if (id in it.excluded) it.excluded - id else it.excluded + id) }

    /** Back to the choices, once a run's results have been seen. */
    fun reset() = update { if (it.working) it else State() }

    /** The part of a run that "stop here" ends alone, so that the run goes on with what it has found so far. */
    @Volatile
    internal var endable: kotlinx.coroutines.Job? = null

    /** Ends the scan where it is and goes on to look for fixes for what it checked; any other run is stopped, keeping its results. */
    fun finishNow(context: Context) {
        val part = endable
        if (state.value.phase == Phase.SCANNING && part != null) part.cancel() else stop(context)
    }

    fun stop(context: Context) {
        context.workManager.cancelUniqueWork(TAG)
        // A job that had not started yet never gets to say it has stopped
        settle()
    }

    /** Ends a run that was stopped or failed part way, keeping what there is. */
    internal fun settle() = update { run ->
        val it = run.copy(active = emptyList())
        when (it.phase) {
            Phase.SCANNING -> it.copy(phase = if (it.checked.isEmpty()) Phase.START else Phase.REPORT)
            Phase.FINDING -> it.copy(phase = Phase.REPORT)
            Phase.FIXING -> it.copy(phase = Phase.DONE)
            Phase.TRACKING -> it.copy(phase = Phase.TRACKED)
            Phase.IMPORTING -> it.copy(phase = Phase.IMPORTED)
            else -> it
        }
    }

    internal const val TAG = "LibraryTools"
    internal const val KEY_ACTION = "action"
}

/** Runs a scan, a fix or bulk tracking with a progress notification, so that the app stays free to use. */
class LibraryJob(private val context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun getForegroundInfo() = ForegroundInfo(
        ID_PROGRESS,
        progress().build(),
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0,
    )

    override suspend fun doWork(): Result {
        val action = inputData.getString(LibraryTools.KEY_ACTION)?.let(LibraryTools.Action::valueOf)
            ?: return Result.failure()
        // A restart after the app was killed has no report to fix from: leave it
        if (!LibraryTools.state.value.working) return Result.success()
        setForegroundSafely()
        return try {
            when (action) {
                LibraryTools.Action.SCAN -> scan(full = false)
                LibraryTools.Action.FULL_SCAN -> scan(full = true)
                LibraryTools.Action.FIX -> fix()
                LibraryTools.Action.TRACK -> track()
                LibraryTools.Action.IMPORT -> import()
            }
            notifyDone()
            Result.success()
        } finally {
            LibraryTools.settle()
            context.cancelNotification(ID_PROGRESS)
        }
    }

    private fun chosen(id: Long) = LibraryTools.state.value.ids.let { it.isEmpty() || id in it }

    private suspend fun scan(full: Boolean) {
        val doctor = LibraryDoctor()
        val skip = ScanSkip.entries.get()
        val library = doctor.library().filter { chosen(it.id) && ScanSkip.key(it) !in skip }
        LibraryTools.update { it.copy(total = library.size) }
        coroutineScope {
            val part = launch {
                doctor.scan(library, full, onStart = { begin(it.title) }) { result ->
                    LibraryTools.update {
                        it.copy(done = it.done + 1, checked = it.checked + result, active = it.active - result.manga.title)
                    }
                    showProgress()
                }
            }
            LibraryTools.endable = part
            try {
                part.join()
            } finally {
                LibraryTools.endable = null
            }
        }
        findFixes(doctor)
    }

    /** Looks for a fix for each problem, so that the report has something to approve. */
    private suspend fun findFixes(doctor: LibraryDoctor) {
        val broken = LibraryTools.state.value.broken
        LibraryTools.lastProblems.set(broken.map { "${it.manga.id}" }.toSet())
        LibraryTools.update {
            it.copy(phase = LibraryTools.Phase.FINDING, done = 0, total = broken.size, active = emptyList())
        }
        doctor.onSearching = { name -> LibraryTools.update { it.copy(searching = name) } }
        val targets = if (broken.isEmpty()) emptyList() else doctor.searchSources(LibraryTools.state.value.checked)
        val slots = Semaphore(PARALLEL_FINDS)
        coroutineScope {
            broken.map { entry ->
                async {
                    slots.withPermit {
                        begin(entry.manga.title)
                        val found = doctor.propose(entry, targets)
                        LibraryTools.update {
                            it.copy(
                                done = it.done + 1,
                                active = it.active - entry.manga.title,
                                // A near name is offered unticked
                                excluded = if (found?.sure == false) it.excluded + entry.manga.id else it.excluded,
                                proposals = if (found == null) {
                                    it.proposals
                                } else {
                                    it.proposals + (entry.manga.id to found)
                                },
                            )
                        }
                        showProgress()
                    }
                }
            }.awaitAll()
        }
        LibraryTools.update { it.copy(phase = LibraryTools.Phase.REPORT, searching = "") }
    }

    /** Does what was approved. */
    private suspend fun fix() {
        val state = LibraryTools.state.value
        val titles = state.checked.associate { it.manga.id to it.manga.title }
        state.approved.forEach { id ->
            val title = titles[id].orEmpty()
            begin(title)
            val proposal = state.proposals.getValue(id)
            val done = proposal.apply()
            ActivityLog.add(
                if (proposal.chapters == null) "Cover" else "Moved",
                title,
                (if (done) "" else "failed, ") + "from ${proposal.source}" + (proposal.chapters?.let { ", $it chapters" } ?: ""),
            )
            LibraryTools.update {
                if (done) LibraryTools.lastProblems.set(LibraryTools.lastProblems.get() - "$id")
                it.copy(done = it.done + 1, fixed = if (done) it.fixed + id else it.fixed, active = it.active - title)
            }
            showProgress()
        }
        LibraryTools.update { it.copy(phase = LibraryTools.Phase.DONE) }
    }

    /** Adds the entries to the signed-in tracking services, leaving alone those already on all of them. */
    private suspend fun track() {
        val getTracks = Injekt.get<GetTracks>()
        val addTracks = Injekt.get<AddTracks>()
        val sources = Injekt.get<SourceManager>()
        val services = Injekt.get<TrackerManager>().loggedInTrackers()
        val pending = Injekt.get<GetFavorites>().await().filter { manga ->
            if (!chosen(manga.id) || skipsTracking(manga)) return@filter false
            val source = sources.getOrStub(manga.source)
            val have = getTracks.await(manga.id).map { it.trackerId }.toSet()
            services.any { it.id !in have && (it !is EnhancedTracker || it.accept(source)) }
        }
        LibraryTools.update { it.copy(total = pending.size) }
        // A few at a time: each service keeps to its own rate limit
        val slots = Semaphore(PARALLEL_TRACKING)
        coroutineScope {
            pending.map { manga ->
                async {
                    slots.withPermit {
                        begin(manga.title)
                        val before = getTracks.await(manga.id).size
                        addTracks.bindByTitle(manga)
                        // Services tied to one source find their own entry
                        addTracks.bindEnhancedTrackers(manga, sources.getOrStub(manga.source), byTitle = false)
                        val after = getTracks.await(manga.id).size
                        if (after == before) ActivityLog.add("Not tracked", manga.title, "no service lists it under this name")
                        LibraryTools.update {
                            it.copy(
                                done = it.done + 1,
                                active = it.active - manga.title,
                                tracked = it.tracked + after - before,
                                untracked = if (after == 0) it.untracked + manga else it.untracked,
                            )
                        }
                        showProgress()
                    }
                }
            }.awaitAll()
        }
        LibraryTools.update { it.copy(phase = LibraryTools.Phase.TRACKED) }
    }

    /** Finds each title on a source, adds it, and ties it to the services so that reading progress comes along. */
    private suspend fun import() {
        val doctor = LibraryDoctor()
        val addTracks = Injekt.get<AddTracks>()
        val sources = Injekt.get<SourceManager>()
        val titles = LibraryTools.state.value.titles
        val targets = doctor.searchSources(emptyList())
        LibraryTools.update { it.copy(total = titles.size) }
        val slots = Semaphore(PARALLEL_FINDS)
        coroutineScope {
            titles.map { title ->
                async {
                    slots.withPermit {
                        begin(title)
                        val manga = doctor.add(title, targets)
                        if (manga != null) {
                            addTracks.bindByTitle(manga)
                            addTracks.bindEnhancedTrackers(manga, sources.getOrStub(manga.source), byTitle = false)
                        }
                        LibraryTools.update {
                            it.copy(
                                done = it.done + 1,
                                active = it.active - title,
                                imported = if (manga == null) it.imported else it.imported + manga,
                                missing = if (manga == null) it.missing + title else it.missing,
                            )
                        }
                        showProgress()
                    }
                }
            }.awaitAll()
        }
        LibraryTools.update { it.copy(phase = LibraryTools.Phase.IMPORTED) }
    }

    private fun begin(title: String) {
        LibraryTools.update { it.copy(active = it.active + title) }
        showProgress()
    }

    private fun open(): PendingIntent = PendingIntent.getActivity(
        context,
        ID_PROGRESS,
        Intent(context, MainActivity::class.java)
            .setAction(ACTION_SHOW)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun progress(): NotificationCompat.Builder {
        val state = LibraryTools.state.value
        return context.notificationBuilder(Notifications.CHANNEL_LIBRARY_PROGRESS) {
            setSmallIcon(R.drawable.ic_refresh_24dp)
            setContentTitle("${context.stringResource(state.title)} (${state.done}/${state.total})")
            // As the library update does: the entries being worked on, unless notifications are to hide them
            if (!Injekt.get<SecurityPreferences>().hideNotificationContent.get()) {
                val titles = state.active.joinToString("\n")
                setContentText(state.active.firstOrNull())
                setStyle(NotificationCompat.BigTextStyle().bigText(titles))
            }
            setProgress(state.total, state.done, state.total == 0)
            setContentIntent(open())
            setOngoing(true)
            setOnlyAlertOnce(true)
            addAction(
                R.drawable.ic_close_24dp,
                context.stringResource(tachiyomi.i18n.MR.strings.action_cancel),
                context.workManager.createCancelPendingIntent(id),
            )
        }
    }

    private fun showProgress() = context.notify(ID_PROGRESS, progress().build())

    private fun notifyDone() {
        val state = LibraryTools.state.value
        context.notify(ID_DONE, Notifications.CHANNEL_LIBRARY_PROGRESS) {
            setSmallIcon(R.drawable.ic_done_24dp)
            setContentTitle(context.stringResource(state.title))
            setContentText(
                when (state.phase) {
                    LibraryTools.Phase.REPORT ->
                        context.stringResource(
                            KMR.strings.tachiredo_doctor_review,
                            state.broken.size,
                            state.proposals.size,
                        )
                    LibraryTools.Phase.DONE ->
                        context.stringResource(KMR.strings.tachiredo_doctor_fixed, state.fixed.size, state.total)
                    LibraryTools.Phase.IMPORTED -> context.stringResource(
                        KMR.strings.tachiredo_import_done,
                        state.imported.size,
                        state.total,
                    )
                    else -> context.stringResource(KMR.strings.tachiredo_track_all_done, state.tracked, state.total)
                },
            )
            setContentIntent(open())
            setAutoCancel(true)
        }
    }

    companion object {
        const val ACTION_SHOW = "app.tachiredo.SHOW_LIBRARY_TOOLS"
        private const val ID_PROGRESS = -901
        private const val ID_DONE = -902
        private const val PARALLEL_TRACKING = 4
        private const val PARALLEL_FINDS = 3
    }
}

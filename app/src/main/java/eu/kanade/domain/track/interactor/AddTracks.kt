package eu.kanade.domain.track.interactor

import android.app.Application
import app.tachiredo.doctor.Replacement
import app.tachiredo.source.KotatsuSource
import app.tachiredo.source.skipsTracking
import eu.kanade.domain.track.model.toDbTrack
import eu.kanade.domain.track.model.toDomainTrack
import eu.kanade.domain.track.service.TrackPreferences
import eu.kanade.tachiyomi.data.database.models.Track
import eu.kanade.tachiyomi.data.track.EnhancedTracker
import eu.kanade.tachiyomi.data.track.Tracker
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import logcat.LogPriority
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.lang.withNonCancellableContext
import tachiyomi.core.common.util.lang.withUIContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.history.interactor.GetHistory
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.domain.track.interactor.GetTracks
import tachiyomi.domain.track.interactor.InsertTrack
import tachiyomi.i18n.kmk.KMR
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlin.coroutines.cancellation.CancellationException

class AddTracks(
    private val insertTrack: InsertTrack,
    private val syncChapterProgressWithTrack: SyncChapterProgressWithTrack,
    private val getChaptersByMangaId: GetChaptersByMangaId,
    private val trackerManager: TrackerManager,
) {

    // TODO: update all trackers based on common data
    suspend fun bind(tracker: Tracker, item: Track, mangaId: Long) = withNonCancellableContext {
        withIOContext {
            val allChapters = getChaptersByMangaId.await(mangaId)
            val hasReadChapters = allChapters.any { it.read }
            tracker.bind(item, hasReadChapters)

            var track = item.toDomainTrack(idRequired = false) ?: return@withIOContext

            insertTrack.await(track)

            // TODO: merge into [SyncChapterProgressWithTrack]?
            // Update chapter progress if newer chapters marked read locally
            if (hasReadChapters) {
                val latestLocalReadChapterNumber = allChapters
                    .sortedBy { it.chapterNumber }
                    .takeWhile { it.read }
                    .lastOrNull()
                    ?.chapterNumber ?: -1.0

                if (latestLocalReadChapterNumber > track.lastChapterRead) {
                    /* KMK -->
                    // This code causes issue NOT settings remote-track's status
                    track = track.copy(
                        lastChapterRead = latestLocalReadChapterNumber,
                    )
                    KMK <-- */
                    tracker.setRemoteLastChapterRead(track.toDbTrack(), latestLocalReadChapterNumber.toInt())
                        // KMK -->
                        .toDomainTrack(idRequired = false)
                        ?.let { track = it }
                    // KMK <--
                }

                if (track.startDate <= 0) {
                    val firstReadChapterDate = Injekt.get<GetHistory>().await(mangaId)
                        .mapNotNull { it.readAt?.takeIf { readAt -> readAt.time > 0 } }
                        .minOrNull()

                    firstReadChapterDate?.let {
                        val startDate = firstReadChapterDate.time
                        track = track.copy(
                            startDate = startDate,
                        )
                        tracker.setRemoteStartDate(track.toDbTrack(), startDate)
                    }
                }
            }

            syncChapterProgressWithTrack.await(mangaId, track, tracker)
                // KMK -->
                ?.let {
                    val context = Injekt.get<Application>()
                    withUIContext {
                        context.toast(context.stringResource(KMR.strings.sync_progress_from_trackers_up_to_chapter, it))
                    }
                }
            // KMK <--
        }
    }

    /** Title searches are slow: they must not hold up adding to the library. */
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * Tracks the entry on every signed-in service that lists it under the same name, and returns how many were
     * added. Only an exact name counts (any name the source lists for it): a wrong entry on someone's list is worse than a missing one.
     */
    suspend fun bindByTitle(manga: Manga): Int = withIOContext {
        if (skipsTracking(manga)) return@withIOContext 0
        val tracked = Injekt.get<GetTracks>().await(manga.id).map { it.trackerId }.toSet()
        trackerManager.loggedInTrackers()
            .filter { it !is EnhancedTracker && it.id !in tracked }
            // Hardcover lists books: a comic of the same name there is something else
            .filter { it.id != trackerManager.hardcover.id || isText(manga.source) }
            .count { service ->
                try {
                    // The tracking site may know it under another name: the ones its source lists are tried too
                    val names = Replacement.names(manga.ogTitle, manga.memo)
                    suspend fun find(queries: List<String>, known: List<String>) = queries.firstNotNullOfOrNull { query ->
                        service.search(query).firstOrNull { hit ->
                            known.withIndex().any { (i, name) -> (i == 0 || Replacement.key(name).length >= 5) && Replacement.sameTitle(hit.title, name) }
                        }
                    }
                    val match = find(Replacement.queries(names), names) ?: run {
                        // The service may list it only under a name the source never gave: romaji, or another translation
                        val aliases = app.tachiredo.doctor.WebCover.aliases(names)
                        val known = (names + aliases).distinctBy(Replacement::key).filter { Replacement.key(it).isNotEmpty() }
                        if (aliases.isEmpty()) null else find(known.drop(names.size).take(6), known)
                    } ?: return@count false
                    service.register(match, manga.id)
                    app.tachiredo.doctor.ActivityLog.add("Tracked", manga.title, service.name)
                    true
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    logcat(LogPriority.WARN, e) { "Could not track ${manga.title} on ${service.name}" }
                    app.tachiredo.doctor.ActivityLog.add("Tracking failed", manga.title, "${service.name}: ${e.message}")
                    false
                }
            }
    }

    private fun isText(sourceId: Long) = (Injekt.get<SourceManager>().get(sourceId) as? KotatsuSource)?.isText == true

    suspend fun bindEnhancedTrackers(
        manga: Manga,
        source: Source,
        byTitle: Boolean = true,
    ) = withNonCancellableContext {
        if (skipsTracking(manga)) return@withNonCancellableContext
        // Every way into the library comes through here
        if (byTitle && Injekt.get<TrackPreferences>().autoTrackNewEntries.get()) {
            background.launch { bindByTitle(manga) }
        }
        withIOContext {
            trackerManager.loggedInTrackers()
                .filterIsInstance<EnhancedTracker>()
                .filter { it.accept(source) }
                .forEach { service ->
                    try {
                        service.match(manga)?.let { track ->
                            track.manga_id = manga.id
                            (service as Tracker).bind(track)
                            insertTrack.await(track.toDomainTrack(idRequired = false)!!)

                            syncChapterProgressWithTrack.await(
                                manga.id,
                                track.toDomainTrack(idRequired = false)!!,
                                service,
                            )
                                // KMK -->
                                ?.let {
                                    val context = Injekt.get<Application>()
                                    withUIContext {
                                        context.toast(context.stringResource(KMR.strings.sync_progress_from_trackers_up_to_chapter, it))
                                    }
                                }
                            // KMK <--
                        }
                    } catch (e: Exception) {
                        logcat(
                            LogPriority.WARN,
                            e,
                        ) { "Could not match manga: ${manga.title} with service $service" }
                    }
                }
        }
    }
}

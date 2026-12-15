package app.tachiredo.track

import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.data.database.models.Track
import eu.kanade.tachiyomi.data.track.BaseTracker
import eu.kanade.tachiyomi.data.track.model.TrackSearch
import eu.kanade.tachiyomi.network.awaitSuccess
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import tachiyomi.i18n.MR
import tachiyomi.domain.track.model.Track as DomainTrack

/** A service whose reading list can be read, to bring its titles into the library. */
interface ListTracker {
    suspend fun libraryTitles(): List<String>
}

/** What a service already holds for one title. */
class RemoteEntry(val status: Long, val chapters: Double, val score: Double)

/**
 * The trackers taken from Kotatsu-Redo. They differ only in how they ask their service: the rest, keeping one
 * list entry per title with a status, a chapter and a score out of ten, is the same for all of them.
 */
abstract class ExtraTracker(id: Long, name: String) : BaseTracker(id, name), ListTracker {

    protected abstract suspend fun entry(remoteId: Long): RemoteEntry?

    protected abstract suspend fun save(track: Track, isNew: Boolean)

    /** A request with the sign-in of this service, renewed once if it has run out. */
    protected abstract suspend fun call(request: Request.Builder): String

    protected suspend fun getJson(url: String) = JSONObject(call(Request.Builder().url(url)))

    protected suspend fun send(method: String, url: String, body: JSONObject): String =
        call(Request.Builder().url(url).method(method, body.toString().toRequestBody(JSON)))

    protected suspend fun execute(request: Request): String = client.newCall(request).awaitSuccess().use {
        it.body.string()
    }

    override suspend fun bind(track: Track, hasReadChapters: Boolean): Track {
        val remote = entry(track.remote_id)
        if (remote != null) {
            track.apply(remote)
            if (track.status != COMPLETED && track.status != REREADING && hasReadChapters) track.status = READING
            save(track, isNew = false)
        } else {
            track.status = if (hasReadChapters) READING else PLAN_TO_READ
            track.score = 0.0
            save(track, isNew = true)
        }
        return track
    }

    override suspend fun update(track: Track, didReadChapter: Boolean): Track {
        if (track.status != COMPLETED && didReadChapter) {
            if (track.total_chapters > 0 && track.last_chapter_read.toLong() == track.total_chapters) {
                track.status = COMPLETED
            } else if (track.status != REREADING) {
                track.status = READING
            }
        }
        save(track, isNew = false)
        return track
    }

    override suspend fun refresh(track: Track): Track {
        track.apply(entry(track.remote_id) ?: error("Not in your $name list"))
        return track
    }

    private fun Track.apply(remote: RemoteEntry) {
        status = remote.status
        last_chapter_read = maxOf(remote.chapters, last_chapter_read)
        score = remote.score
    }

    protected fun result(remoteId: Long, title: String, url: String, cover: String?) =
        TrackSearch.create(id).also {
            it.remote_id = remoteId
            it.title = title
            it.tracking_url = url
            it.cover_url = cover.orEmpty()
        }

    override suspend fun login(username: String, password: String) = login(password)

    abstract suspend fun login(secret: String)

    override fun getScoreList(): ImmutableList<String> = SCORES

    override fun displayScore(track: DomainTrack) = track.score.toInt().toString()

    override fun getStatusList() = listOf(READING, COMPLETED, ON_HOLD, DROPPED, PLAN_TO_READ, REREADING)

    override fun getStatus(status: Long): StringResource? = when (status) {
        READING -> MR.strings.reading
        PLAN_TO_READ -> MR.strings.plan_to_read
        COMPLETED -> MR.strings.completed
        ON_HOLD -> MR.strings.on_hold
        DROPPED -> MR.strings.dropped
        REREADING -> MR.strings.repeating
        else -> null
    }

    override fun getReadingStatus() = READING

    override fun getRereadingStatus() = REREADING

    override fun getCompletionStatus() = COMPLETED

    override fun hasNotStartedReading(status: Long) = status == PLAN_TO_READ

    companion object {
        const val READING = 1L
        const val COMPLETED = 2L
        const val ON_HOLD = 3L
        const val DROPPED = 4L
        const val PLAN_TO_READ = 5L
        const val REREADING = 6L

        private val SCORES = IntRange(0, 10).map(Int::toString).toImmutableList()
        private val JSON = "application/json; charset=utf-8".toMediaType()

        fun JSONObject.text(key: String): String? = if (isNull(key)) null else optString(key).takeIf { it.isNotBlank() }

        fun JSONArray?.objects(): List<JSONObject> =
            if (this == null) emptyList() else (0 until length()).mapNotNull(::optJSONObject)
    }
}

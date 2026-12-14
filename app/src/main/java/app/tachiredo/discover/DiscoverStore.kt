package app.tachiredo.discover

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import tachiyomi.core.common.preference.PreferenceStore
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Saved series and custom feeds. Kept in preferences, so app backups carry them. */
@Serializable
data class DiscoverLibrary(
    val saved: List<Long> = emptyList(),
    val feeds: List<Feed> = emptyList(),
    /** "Not interested": left out of every list. */
    val hidden: List<Long> = emptyList(),
    /** Which part of my list a saved title is in. */
    val segments: Map<Long, Segment> = emptyMap(),
)

enum class Segment(val label: String) {
    PLANNED("Planned"),
    READING("Reading"),
    FINISHED("Finished"),
    DROPPED("Dropped"),
}

object DiscoverStore {

    private fun preference() = Injekt.get<PreferenceStore>().getString("tachiredo_discover", "")

    fun decode(text: String): DiscoverLibrary? = runCatching { Json.decodeFromString<DiscoverLibrary>(text) }.getOrNull()

    fun get(): DiscoverLibrary = decode(preference().get()) ?: DiscoverLibrary()

    fun export(): String = Json.encodeToString(get())

    fun set(library: DiscoverLibrary) = preference().set(Json.encodeToString(library))

    /** Adds what [text] holds to what is here. False if it is not an export. */
    fun import(text: String): Boolean {
        val other = decode(text.trim()) ?: return false
        val own = get()
        set(
            DiscoverLibrary(
                saved = (own.saved + other.saved).distinct(),
                feeds = (other.feeds + own.feeds).distinctBy { it.name },
                hidden = (own.hidden + other.hidden).distinct(),
                segments = other.segments + own.segments,
            ),
        )
        return true
    }

    fun toggleSaved(id: Long): Boolean {
        val own = get()
        val saved = id !in own.saved
        set(own.copy(saved = if (saved) listOf(id) + own.saved else own.saved - id))
        return saved
    }

    fun toggleHidden(id: Long): Boolean {
        val own = get()
        val hidden = id !in own.hidden
        set(own.copy(hidden = if (hidden) own.hidden + id else own.hidden - id))
        return hidden
    }

    fun setSegment(id: Long, segment: Segment?) = set(
        get().let { it.copy(segments = if (segment == null) it.segments - id else it.segments + (id to segment)) },
    )

    fun saveFeed(feed: Feed) = set(get().let { it.copy(feeds = it.feeds.filterNot { f -> f.name == feed.name } + feed) })

    fun deleteFeed(name: String) = set(get().let { it.copy(feeds = it.feeds.filterNot { f -> f.name == name }) })
}

package app.tachiredo.discover

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import tachiyomi.core.common.preference.PreferenceStore
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Saved series and custom feeds. Kept in preferences, so app backups carry them. */
@Serializable
data class DiscoverLibrary(val saved: List<Long> = emptyList(), val feeds: List<Feed> = emptyList())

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

    fun saveFeed(feed: Feed) = set(get().let { it.copy(feeds = it.feeds.filterNot { f -> f.name == feed.name } + feed) })

    fun deleteFeed(name: String) = set(get().let { it.copy(feeds = it.feeds.filterNot { f -> f.name == name }) })
}

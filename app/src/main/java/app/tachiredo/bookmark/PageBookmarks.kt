package app.tachiredo.bookmark

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import tachiyomi.core.common.preference.PreferenceStore
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** One remembered page. Keyed by urls, not database ids, so it survives a backup restore. */
@Serializable
data class PageBookmark(
    val source: Long,
    val mangaUrl: String,
    val chapterUrl: String,
    val page: Int,
    val title: String,
    val chapter: String,
    val createdAt: Long,
    val note: String = "",
) {
    fun sameSpot(other: PageBookmark) =
        source == other.source && chapterUrl == other.chapterUrl && page == other.page
}

object PageBookmarks {

    // shortcut: one JSON preference, move to a database table if people keep thousands
    private fun preference() = Injekt.get<PreferenceStore>().getString("tachiredo_page_bookmarks", "[]")

    fun decode(json: String): List<PageBookmark> =
        runCatching { Json.decodeFromString<List<PageBookmark>>(json) }.getOrDefault(emptyList())

    /** Newest first; a page already bookmarked is not listed twice. */
    fun merge(old: List<PageBookmark>, new: List<PageBookmark>): List<PageBookmark> =
        (old + new.filterNot { added -> old.any(added::sameSpot) }).sortedByDescending { it.createdAt }

    fun all(): List<PageBookmark> = decode(preference().get())

    fun add(bookmarks: List<PageBookmark>) = preference().set(Json.encodeToString(merge(all(), bookmarks)))

    fun note(bookmark: PageBookmark, text: String) = preference().set(
        Json.encodeToString(all().map { if (bookmark.sameSpot(it)) it.copy(note = text.trim()) else it }),
    )

    fun remove(bookmark: PageBookmark) =
        preference().set(Json.encodeToString(all().filterNot(bookmark::sameSpot)))
}

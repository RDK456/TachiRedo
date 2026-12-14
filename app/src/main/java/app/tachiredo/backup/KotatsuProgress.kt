package app.tachiredo.backup

import app.tachiredo.bookmark.PageBookmark
import app.tachiredo.bookmark.PageBookmarks
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.chapter.model.ChapterUpdate
import tachiyomi.domain.history.interactor.UpsertHistory
import tachiyomi.domain.history.model.HistoryUpdate
import tachiyomi.domain.manga.model.Manga
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.Date

/** Applies imported Kotatsu reading state the first time a manga's chapter list is known. */
object KotatsuProgress {

    private fun preference(source: Long, url: String) =
        Injekt.get<PreferenceStore>().getString(Preference.appStateKey("kotatsu_pending_${source}_$url"), "")

    fun store(pending: Map<Pair<Long, String>, PendingProgress>) {
        pending.forEach { (key, value) -> preference(key.first, key.second).set(Json.encodeToString(value)) }
    }

    /** Returns the updates to write, or null while the chapter it was read up to is not in the list. */
    fun plan(chapters: List<Chapter>, progress: PendingProgress): Pair<List<ChapterUpdate>, Chapter?>? {
        fun Chapter.kotatsuId() = (memo["id"] as? JsonPrimitive)?.longOrNull
        val target = chapters.find { it.kotatsuId() == progress.chapter }
        if (progress.chapter != 0L && target == null) return null

        val updates = chapters.mapNotNull { chapter ->
            val isTarget = chapter.id == target?.id
            // sourceOrder 0 is the newest, so anything above the target's was read before it
            val read = (target != null && chapter.sourceOrder > target.sourceOrder) || (isTarget && progress.finished)
            val bookmark = progress.bookmarks.any { it.chapterId == chapter.kotatsuId() }
            val page = progress.page.toLong().takeIf { isTarget && !progress.finished && it > 0 }
            if (!read && !bookmark && page == null) return@mapNotNull null
            ChapterUpdate(
                id = chapter.id,
                read = true.takeIf { read },
                bookmark = true.takeIf { bookmark },
                lastPageRead = page,
            )
        }
        return updates to target
    }

    suspend fun apply(manga: Manga, chapters: List<Chapter>, update: suspend (List<ChapterUpdate>) -> Unit) {
        val preference = preference(manga.source, manga.url)
        val stored = preference.get().ifEmpty { return }
        val progress = Json.decodeFromString<PendingProgress>(stored)
        val (updates, target) = plan(chapters, progress) ?: return
        update(updates)
        PageBookmarks.add(
            progress.bookmarks.mapNotNull { mark ->
                val chapter = chapters.find { (it.memo["id"] as? JsonPrimitive)?.longOrNull == mark.chapterId }
                    ?: return@mapNotNull null
                PageBookmark(manga.source, manga.url, chapter.url, mark.page, manga.title, chapter.name, mark.createdAt)
            },
        )
        if (target != null && progress.readAt > 0) {
            Injekt.get<UpsertHistory>()
                .await(HistoryUpdate(target.id, Date(progress.readAt), progress.duration))
        }
        preference.delete()
    }
}

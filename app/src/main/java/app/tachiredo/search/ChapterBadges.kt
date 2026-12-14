package app.tachiredo.search

import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import eu.kanade.presentation.util.formatChapterNumber
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeout
import mihon.domain.source.interactor.UpdateMangaFromRemote
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.domain.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.manga.model.Manga
import tachiyomi.presentation.core.components.Badge
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.seconds

private class Counted(val chapters: Int, val latest: Double?)

private val counted = ConcurrentHashMap<Long, Counted>()

// Few at a time: these ride along with a search and must not slow it
private val fetches = Semaphore(3)

/** Chapters already on the phone, else asked from the source; only covers that are on screen ask. */
private suspend fun count(manga: Manga): Counted? = withIOContext {
    counted[manga.id] ?: try {
        val stored = Injekt.get<GetChaptersByMangaId>()
        var chapters = stored.await(manga.id)
        if (chapters.isEmpty()) {
            fetches.withPermit {
                withTimeout(20.seconds) {
                    Injekt.get<UpdateMangaFromRemote>().invoke(manga, fetchChapters = true).getOrThrow()
                }
            }
            chapters = stored.await(manga.id)
        }
        Counted(chapters.size, chapters.maxOfOrNull { it.chapterNumber }?.takeIf { it >= 0 })
            .also { counted[manga.id] = it }
    } catch (e: Throwable) {
        // A scroll away cancels; anything else just leaves the cover without numbers until next time
        if (e is CancellationException && e !is kotlinx.coroutines.TimeoutCancellationException) throw e
        null
    }
}

/** "57 ch" and "#50" on a search result's cover: how many chapters, and the newest one's number. */
@Composable
fun RowScope.ChapterBadges(manga: Manga) {
    val count by produceState(counted[manga.id], manga.id) { value = count(manga) }
    count?.takeIf { it.chapters > 0 }?.let { found ->
        Badge(text = "${found.chapters} ch")
        found.latest?.let {
            Badge(
                text = "#${formatChapterNumber(it)}",
                color = MaterialTheme.colorScheme.tertiary,
                textColor = MaterialTheme.colorScheme.onTertiary,
            )
        }
    }
}

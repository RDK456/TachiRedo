package app.tachiredo.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import eu.kanade.tachiyomi.data.download.DownloadProvider
import eu.kanade.tachiyomi.data.download.model.Download
import eu.kanade.tachiyomi.ui.manga.ChapterList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.SourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

private val picture = Regex("(?i).*\\.(jpe?g|png|webp|gif|avif)$")

/** The first saved page of a downloaded chapter. Nothing is fetched for chapters that are not on the phone. */
@Composable
fun chapterThumbnail(manga: Manga, item: ChapterList.Item): Any? {
    val saved = item.downloadState == Download.State.DOWNLOADED
    val uri by produceState<Any?>(null, item.chapter.id, saved) {
        value = if (!saved) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    Injekt.get<DownloadProvider>().findChapterDir(
                        item.chapter.name,
                        item.chapter.scanlator,
                        item.chapter.url,
                        manga.ogTitle,
                        Injekt.get<SourceManager>().getOrStub(manga.source),
                    )?.takeIf { it.isDirectory }
                        ?.listFiles()
                        ?.filter { picture.matches(it.name.orEmpty()) }
                        ?.minByOrNull { it.name.orEmpty() }
                        ?.uri
                }.getOrNull()
            }
        }
    }
    return uri
}

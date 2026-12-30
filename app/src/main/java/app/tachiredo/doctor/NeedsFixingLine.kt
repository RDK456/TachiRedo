package app.tachiredo.doctor

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import eu.kanade.domain.chapter.model.toSChapter
import eu.kanade.tachiyomi.extension.ExtensionManager
import eu.kanade.tachiyomi.extension.model.Extension
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.util.system.isOnline
import kotlinx.coroutines.withTimeoutOrNull
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.domain.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.source.local.LocalSource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException

/** The sources of installed extensions that no repository lists any more. */
internal fun List<Extension.Installed>.droppedSources(): Set<Long> =
    filter { it.isObsolete }.flatMapTo(mutableSetOf()) { extension -> extension.sources.map { it.id } }

/** Which of the dropped sources no longer open a page. Each is asked once a run. */
private object DeadSources {
    private val known = ConcurrentHashMap<Long, Boolean>()

    suspend fun among(context: Context, dropped: Set<Long>, titles: List<Manga>): Set<Long> = withIOContext {
        val sources = Injekt.get<SourceManager>()
        val chapters = Injekt.get<GetChaptersByMangaId>()
        dropped.filterTo(mutableSetOf()) { id ->
            known[id]?.let { return@filterTo it }
            // Offline everything fails: nothing is concluded then
            if (!context.isOnline()) return@filterTo false
            val source = sources.get(id) as? HttpSource ?: return@filterTo false
            // Two titles, so that one the site removed does not condemn the whole source
            val samples = titles.asSequence().filter { it.source == id }.take(5).toList()
                .mapNotNull { chapters.await(it.id).firstOrNull() }.take(2)
            if (samples.isEmpty()) return@filterTo false
            samples.none { opens(source, it) }.also { known[id] = it }
        }
    }

    private suspend fun opens(source: HttpSource, chapter: Chapter): Boolean = try {
        withTimeoutOrNull(30_000) { source.getPageList(chapter.toSChapter()).isNotEmpty() } == true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        false
    }
}

/** One quiet line under the Library's toolbar, shown only while some titles come from a source that is gone here. */
@Composable
fun NeedsFixingLine(titles: List<Manga>, onClick: (List<Long>) -> Unit) {
    val sources = remember { Injekt.get<SourceManager>() }
    // Until the extensions have loaded every source looks missing
    val ready by sources.isInitialized.collectAsState()
    val installed by sources.sources.collectAsState(emptyList())
    // An extension no repository carries any more gets no fixes, but many still work: its titles are listed only
    // once a page of theirs fails to open. Which are dropped is only known once the repositories have been asked
    val extensions = remember { Injekt.get<ExtensionManager>() }
    val extensionList by extensions.installedExtensionsFlow.collectAsState()
    LaunchedEffect(Unit) { extensions.findAvailableExtensions() }
    val dropped = remember(extensionList) { extensionList.droppedSources() }
    // Only these titles need a scan, not the whole library
    val skip by remember { ScanSkip.entries.changes() }.collectAsState(ScanSkip.entries.get())
    val context = LocalContext.current
    val dead by produceState(emptySet<Long>(), dropped, titles.size) { value = DeadSources.among(context, dropped, titles) }
    val broken = remember(titles, ready, installed, dead, skip) {
        if (!ready) return@remember emptyList()
        titles.filter { it.source != LocalSource.ID && it.source != exh.source.MERGED_SOURCE_ID && (sources.get(it.source) == null || it.source in dead) && ScanSkip.key(it) !in skip }
            .map { it.id }
    }
    val count = broken.size
    if (count == 0) return
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onClick(broken) }.heightIn(min = 40.dp).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Info, contentDescription = null, tint = color)
        Text(
            stringResource(KMR.strings.tachiredo_needs_fixing, count),
            modifier = Modifier.weight(1f),
            color = color,
            style = MaterialTheme.typography.bodySmall,
        )
        Text(
            stringResource(KMR.strings.tachiredo_tools_scan),
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

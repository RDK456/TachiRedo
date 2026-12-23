package app.tachiredo.doctor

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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.source.local.LocalSource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** One quiet line under the Library's toolbar, shown only while some titles come from a source this phone does not have. */
@Composable
fun NeedsFixingLine(titles: List<Manga>, onClick: (List<Long>) -> Unit) {
    val sources = remember { Injekt.get<SourceManager>() }
    // Until the extensions have loaded every source looks missing
    val ready by sources.isInitialized.collectAsState()
    val installed by sources.sources.collectAsState(emptyList())
    // Only these titles need a scan, not the whole library
    val skip by remember { ScanSkip.entries.changes() }.collectAsState(ScanSkip.entries.get())
    val broken = remember(titles, ready, installed, skip) {
        if (!ready) return@remember emptyList()
        titles.filter { it.source != LocalSource.ID && it.source != exh.source.MERGED_SOURCE_ID && sources.get(it.source) == null && ScanSkip.key(it) !in skip }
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

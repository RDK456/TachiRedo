package tachiyomi.presentation.widget

import android.annotation.SuppressLint
import androidx.compose.ui.unit.dp
import androidx.glance.ImageProvider
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.unit.ColorProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import tachiyomi.domain.history.interactor.GetHistory
import tachiyomi.domain.manga.model.MangaCover
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Covers of what was read last, newest first. */
class HistoryGridGlanceWidget : BaseUpdatesGridGlanceWidget() {
    @SuppressLint("RestrictedApi")
    override val foreground = ColorProvider(R.color.appwidget_on_secondary_container)
    override val background = ImageProvider(R.drawable.appwidget_background)
    override val topPadding = 0.dp
    override val bottomPadding = 0.dp

    override fun covers(): Flow<List<MangaCover>> = Injekt.get<GetHistory>()
        .subscribe("", unfinishedManga = null, unfinishedChapter = null, nonLibraryEntries = null)
        .map { list -> list.filter { it.mangaId.toString() !in vaultIds() } }
        .map { history -> history.map { it.coverData.copy(mangaId = it.mangaId) } }
}

class HistoryGridGlanceReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget
        get() = HistoryGridGlanceWidget()
}

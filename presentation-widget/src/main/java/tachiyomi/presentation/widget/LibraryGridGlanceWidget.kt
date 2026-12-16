package tachiyomi.presentation.widget

import android.annotation.SuppressLint
import androidx.compose.ui.unit.dp
import androidx.glance.ImageProvider
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.unit.ColorProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.domain.manga.model.MangaCover
import tachiyomi.domain.manga.model.asMangaCover
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Covers of the library, latest additions first. */
class LibraryGridGlanceWidget : BaseUpdatesGridGlanceWidget() {
    @SuppressLint("RestrictedApi")
    override val foreground = ColorProvider(R.color.appwidget_on_secondary_container)
    override val background = ImageProvider(R.drawable.appwidget_background)
    override val topPadding = 0.dp
    override val bottomPadding = 0.dp

    override fun covers(): Flow<List<MangaCover>> = Injekt.get<GetLibraryManga>()
        .subscribe()
        .map { library -> library.map { it.manga }.filter { it.id.toString() !in vaultIds() }.sortedByDescending { it.dateAdded }.map { it.asMangaCover() } }
}

class LibraryGridGlanceReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget
        get() = LibraryGridGlanceWidget()
}

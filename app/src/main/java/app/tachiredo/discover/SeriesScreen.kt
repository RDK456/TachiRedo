package app.tachiredo.discover

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import coil3.asDrawable
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.size.Size
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.data.saver.Image
import eu.kanade.tachiyomi.data.saver.ImageSaver
import eu.kanade.tachiyomi.data.saver.Location
import eu.kanade.tachiyomi.ui.browse.source.globalsearch.GlobalSearchScreen
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.Locale

class SeriesScreen(private val id: Long) : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(KMR.strings.tachiredo_discover),
                    navigateUp = navigator::pop,
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { padding ->
            CatalogContent(0, Modifier.padding(padding)) { catalog ->
                catalog.byId[id]?.let { Details(catalog, it, Modifier.padding(padding)) }
            }
        }
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun Details(catalog: Catalog, series: Series, modifier: Modifier) {
        val navigator = LocalNavigator.currentOrThrow
        val uriHandler = LocalUriHandler.current
        var saved by remember { mutableStateOf(series.id in DiscoverStore.get().saved) }
        var fullCover by remember { mutableStateOf(false) }
        val context = LocalContext.current
        var hidden by remember { mutableStateOf(series.id in DiscoverStore.get().hidden) }
        var segment by remember { mutableStateOf(DiscoverStore.get().segments[series.id]) }
        val similar = remember(catalog, series) { CatalogQuery.similar(catalog.series, series) }

        Column(
            modifier = modifier
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PosterCard(
                series.cover,
                "",
                Modifier
                    .width(220.dp)
                    .align(Alignment.CenterHorizontally),
                shared = "",
            ) { fullCover = true }
            Text(series.title, style = MaterialTheme.typography.headlineSmall)
            Text(
                listOfNotNull(
                    (series.authors.orEmpty() + series.artists.orEmpty()).distinct().joinToString().ifEmpty { null },
                    series.year?.toString(),
                    series.status,
                    series.totalChapters?.let { "$it ch" },
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { navigator.push(GlobalSearchScreen(series.title)) }) {
                    Text(stringResource(KMR.strings.tachiredo_find_in_sources))
                }
                OutlinedButton(onClick = { saved = DiscoverStore.toggleSaved(series.id) }) {
                    Text(stringResource(if (saved) KMR.strings.tachiredo_saved else MR.strings.action_save))
                }
            }
            if (saved) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Segment.entries.forEach {
                        FilterChip(
                            selected = segment == it,
                            onClick = {
                                segment = it.takeIf { _ -> segment != it }
                                DiscoverStore.setSegment(series.id, segment)
                            },
                            label = { Text(it.label) },
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = {
                        val text = listOfNotNull(series.title, series.links?.english()?.firstOrNull()).joinToString("\n")
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                        context.startActivity(Intent.createChooser(send, series.title))
                    },
                ) { Text(stringResource(MR.strings.action_share)) }
                TextButton(onClick = { hidden = DiscoverStore.toggleHidden(series.id) }) {
                    Text(
                        stringResource(
                            if (hidden) KMR.strings.tachiredo_show_again else KMR.strings.tachiredo_not_interested,
                        ),
                    )
                }
            }
            Text(stringResource(KMR.strings.tachiredo_fan_response), style = MaterialTheme.typography.titleMedium)
            Text(
                listOfNotNull(
                    series.analytics.fanFavouriteDiscoveryPercentile?.let { "Fan rank ${Math.round(it)}" },
                    series.analytics.fanFavouriteRaw?.let { "Fan% ${String.format(Locale.ROOT, "%.1f", it)}" },
                    series.stats.popularity?.let { "Readers $it" },
                    series.stats.meanScore?.let { "Score $it" },
                ).joinToString(" · ").ifEmpty { "—" },
            )
            Text(stringResource(KMR.strings.tachiredo_fan_why), style = MaterialTheme.typography.bodySmall)
            series.description?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                series.tagIds.mapNotNull(catalog.tags::get).take(24).forEach {
                    SuggestionChip(onClick = {}, label = { Text(it) })
                }
            }
            // The catalogue is downloaded text: only web links are offered
            val links = series.links?.english().orEmpty().filter { it.startsWith("https://") }
            if (links.isNotEmpty()) {
                Text(stringResource(KMR.strings.tachiredo_official_english), style = MaterialTheme.typography.titleMedium)
                links.forEach { link ->
                    Text(
                        text = link,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clickable { uriHandler.openUri(link) }
                            .padding(vertical = 4.dp),
                    )
                }
            }
            if (similar.isNotEmpty()) {
                Text(stringResource(KMR.strings.tachiredo_similar), style = MaterialTheme.typography.titleMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(similar, key = { it.id }) {
                        PosterCard(it.cover, it.title, Modifier.width(120.dp)) { navigator.push(SeriesScreen(it.id)) }
                    }
                }
            }
        }
        if (fullCover) CoverDialog(series) { fullCover = false }
    }

    @Composable
    private fun CoverDialog(series: Series, onDismiss: () -> Unit) {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        var withTitle by remember { mutableStateOf(false) }
        Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim),
            ) {
                AsyncImage(
                    model = series.cover,
                    contentDescription = series.title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clickable(onClick = onDismiss),
                )
                Row(
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.surface)
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = withTitle, onCheckedChange = { withTitle = it })
                    Text(stringResource(KMR.strings.tachiredo_include_title), modifier = Modifier.weight(1f))
                    TextButton(
                        onClick = {
                            scope.launch {
                                runCatching { saveCover(context, series, withTitle) }
                                    .onSuccess { context.toast(MR.strings.picture_saved) }
                                    .onFailure { context.toast(it.message) }
                            }
                        },
                    ) { Text(stringResource(MR.strings.action_save)) }
                }
            }
        }
    }

    private suspend fun saveCover(context: Context, series: Series, withTitle: Boolean) = withContext(Dispatchers.IO) {
        val request = ImageRequest.Builder(context)
            .data(series.cover)
            .size(Size.ORIGINAL)
            .allowHardware(false)
            .build()
        val drawable = checkNotNull(context.imageLoader.execute(request).image?.asDrawable(context.resources))
        val width = drawable.intrinsicWidth
        val height = drawable.intrinsicHeight
        val band = if (withTitle) width / 7 else 0
        val bitmap = Bitmap.createBitmap(width, height + band, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.BLACK)
        drawable.setBounds(0, 0, width, height)
        drawable.draw(canvas)
        if (withTitle) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textAlign = Paint.Align.CENTER
                textSize = band * 0.4f
            }
            // Shrink long titles to fit on one line
            paint.textSize *= minOf(1f, width * 0.94f / paint.measureText(series.title))
            canvas.drawText(series.title, width / 2f, height + band * 0.65f, paint)
        }
        Injekt.get<ImageSaver>().save(
            Image.Cover(bitmap = bitmap, name = "${series.title} cover", location = Location.Pictures.create()),
        )
    }
}

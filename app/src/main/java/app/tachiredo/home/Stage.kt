package app.tachiredo.home

import android.text.format.DateUtils
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import tachiyomi.domain.history.model.HistoryWithRelations
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.math.absoluteValue

/**
 * Home's stage, as on the PC: the cover of the title in focus fills the background, blurred, and a row of covers
 * swings past with the focused one raised. Under it: what chapter, how far, when, and a button to carry on.
 */
@Composable
fun Stage(
    history: List<HistoryWithRelations>,
    onContinue: (HistoryWithRelations) -> Unit,
    onOpen: (HistoryWithRelations) -> Unit,
) {
    if (history.isEmpty()) return
    val pager = rememberPagerState { history.size }
    val current = history[pager.currentPage.coerceIn(0, history.lastIndex)]
    Box(
        Modifier.padding(horizontal = 12.dp).fillMaxWidth().height(500.dp).clip(RoundedCornerShape(28.dp)),
    ) {
        // The cover behind everything fades from one title to the next
        Crossfade(current.id, animationSpec = tween(600), label = "stage") { id ->
            val shown = history.firstOrNull { it.id == id } ?: current
            Box(Modifier.fillMaxSize()) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current).data(shown.coverData).size(128).build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().blur(28.dp).graphicsLayer {
                        scaleX = 1.3f
                        scaleY = 1.3f
                        alpha = 0.8f
                    },
                )
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.35f), Color.Black.copy(alpha = 0.2f), MaterialTheme.colorScheme.background)),
                    ),
                )
            }
        }
        Column(Modifier.fillMaxSize().padding(top = 22.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            BoxWithConstraints(Modifier.fillMaxWidth().height(260.dp)) {
                val tile = 160.dp
                HorizontalPager(
                    state = pager,
                    pageSize = PageSize.Fixed(tile),
                    pageSpacing = 12.dp,
                    contentPadding = PaddingValues(horizontal = (maxWidth - tile) / 2),
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                ) { page ->
                    val item = history[page]
                    // 0 when this page is the centred one, 1 when a whole page away
                    val away = ((pager.currentPage - page) + pager.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f)
                    Box(
                        Modifier.width(tile).height(240.dp)
                            .graphicsLayer {
                                val scale = 1f - 0.22f * away
                                scaleX = scale
                                scaleY = scale
                                alpha = 1f - 0.4f * away
                            }
                            .clip(RoundedCornerShape(18.dp))
                            .border(
                                (3 * (1f - away)).dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 1f - away),
                                RoundedCornerShape(18.dp),
                            )
                            .clickable { onOpen(item) },
                    ) {
                        AsyncImage(
                            model = item.coverData,
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
            AnimatedContent(
                current,
                transitionSpec = { (fadeIn(tween(280)) + slideInVertically(tween(280)) { it / 6 }) togetherWith fadeOut(tween(120)) },
                label = "facts",
                modifier = Modifier.padding(horizontal = 20.dp),
            ) { shown ->
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        shown.title,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                        Fact("Chapter", shown.chapterNumber.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() })
                        val total = shown.totalCountCalculated
                        if (total > 0) Fact("Progress", "${shown.readCountCalculated * 100 / total}%")
                        shown.readAt?.let { Fact("Last read", DateUtils.getRelativeTimeSpanString(it.time, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(onClick = { onContinue(shown) }) { Text(stringResource(KMR.strings.tachiredo_continue)) }
                        TextButton(onClick = { onOpen(shown) }) { Text(stringResource(KMR.strings.tachiredo_details)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Fact(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

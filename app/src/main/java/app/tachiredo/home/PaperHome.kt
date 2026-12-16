package app.tachiredo.home

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.flow.map
import tachiyomi.domain.history.interactor.GetHistory
import tachiyomi.domain.history.model.HistoryWithRelations
import tachiyomi.domain.manga.interactor.GetLibraryManga
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** How many of the given read times fell on each of the last [days] days, oldest first. */
internal fun readsPerDay(times: List<Long>, today: LocalDate, days: Int, zone: ZoneId): List<Int> {
    val counts = times.filter { it > 0 }.groupingBy { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }.eachCount()
    return (days - 1 downTo 0).map { counts[today.minusDays(it.toLong())] ?: 0 }
}

/** The top of Home in the Paper theme: one big cover, then the library and the reading line as two cards. */
@Composable
internal fun PaperHero(
    history: List<HistoryWithRelations>,
    onContinue: (HistoryWithRelations) -> Unit,
    onLibrary: () -> Unit,
    onHistory: () -> Unit,
) {
    var index by rememberSaveable { mutableStateOf(0) }
    val current = history.getOrNull(Math.floorMod(index, history.size.coerceAtLeast(1)))
    val times by remember {
        with(app.tachiredo.extras.Vault) {
            Injekt.get<GetHistory>()
                .subscribe("", unfinishedManga = null, unfinishedChapter = null, nonLibraryEntries = null)
                .withoutVault { it.mangaId }
        }.map { list -> list.map { it.readAt?.time ?: 0L } }
    }.collectAsState(emptyList())
    val titles by remember {
        with(app.tachiredo.extras.Vault) {
            Injekt.get<GetLibraryManga>().subscribe().withoutVault { it.manga.id }
        }.map { it.size }
    }.collectAsState(0)
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (current != null) {
            Box(
                Modifier.fillMaxWidth().aspectRatio(0.88f).clip(RoundedCornerShape(34.dp))
                    .background(scheme.surfaceContainer).clickable { onContinue(current) },
            ) {
                Crossfade(current.coverData, animationSpec = tween(450), label = "cover") {
                    AsyncImage(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
                Row(
                    Modifier.align(Alignment.BottomCenter).padding(12.dp).fillMaxWidth().clip(CircleShape)
                        .background(scheme.surfaceContainer).padding(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(Modifier.size(48.dp).clip(CircleShape).background(scheme.primary), Alignment.Center) {
                        Icon(Icons.Outlined.PlayArrow, "Continue", tint = scheme.onPrimary)
                    }
                    Text(
                        current.title,
                        Modifier.weight(1f),
                        color = scheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (history.size > 1) {
                        Box(
                            Modifier.size(48.dp).clip(CircleShape).background(scheme.background).clickable { index-- },
                            Alignment.Center,
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Previous title", tint = scheme.onSurface)
                        }
                        Box(
                            Modifier.size(48.dp).clip(CircleShape).background(scheme.background).clickable { index++ },
                            Alignment.Center,
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowForward, "Next title", tint = scheme.onSurface)
                        }
                    }
                }
            }
        }
        Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Card(Modifier.weight(1f), onLibrary) {
                Text("Library", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
                Text("$titles", fontSize = 38.sp, lineHeight = 42.sp, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
                Text(if (titles == 1) "title" else "titles", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
            Card(Modifier.weight(1.25f), onHistory) {
                val days = readsPerDay(times, LocalDate.now(), 14, ZoneId.systemDefault())
                Text("Your reading", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
                Line(days, Modifier.fillMaxWidth().height(50.dp))
                Text("${days.sum()} titles in 14 days", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Card(modifier: Modifier, onClick: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxHeight().clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        content = content,
    )
}

@Composable
private fun Line(values: List<Int>, modifier: Modifier) {
    val red = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier) {
        val inset = 3.dp.toPx()
        val top = (values.maxOrNull() ?: 0).coerceAtLeast(1)
        val h = size.height - inset * 2
        drawLine(grid, Offset(0f, size.height - inset), Offset(size.width, size.height - inset), 1.dp.toPx())
        val path = Path()
        values.forEachIndexed { i, v ->
            val x = inset + (size.width - inset * 2) * i / (values.size - 1).coerceAtLeast(1)
            val y = inset + h - h * v / top
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, red, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

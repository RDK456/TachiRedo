package app.tachiredo.reader

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import app.tachiredo.doctor.LibraryDoctor
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.domain.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.manga.interactor.GetManga
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File

/** This page next to the same page of the same chapter from another group or source. */
class CompareActivity : ComponentActivity() {
    private class Version(val label: String, val source: HttpSource, val chapter: SChapter)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val here = intent.getStringExtra("file")?.let { decode(File(it).readBytes()) }
        val mangaId = intent.getLongExtra("manga", -1)
        val chapterId = intent.getLongExtra("chapter", -1)
        setContent {
            MaterialTheme(darkColorScheme()) {
                val versions = remember { mutableStateListOf<Version>() }
                var looking by remember { mutableStateOf(true) }
                var picked by remember { mutableIntStateOf(0) }
                var page by remember { mutableIntStateOf(intent.getIntExtra("page", 0)) }
                LaunchedEffect(Unit) {
                    withIOContext {
                        val manga = Injekt.get<GetManga>().await(mangaId)
                        val chapter = Injekt.get<GetChaptersByMangaId>().await(mangaId).firstOrNull { it.id == chapterId }
                        if (manga != null && chapter != null) {
                            LibraryDoctor().sameChapter(manga, chapter.url, chapter.chapterNumber) { label, source, other ->
                                runOnUiThread { versions.add(Version(label, source, other)) }
                            }
                        }
                    }
                    looking = false
                }
                val version = versions.getOrNull(picked)
                val pages by produceState<Result<List<eu.kanade.tachiyomi.source.model.Page>>?>(null, version) {
                    value = null
                    if (version != null) value = withIOContext { runCatching { version.source.getPageList(version.chapter) } }
                }
                val theirs by produceState<Result<Bitmap>?>(null, pages, page) {
                    value = null
                    val list = pages?.getOrNull()
                    if (version != null && !list.isNullOrEmpty()) {
                        value = withIOContext {
                            runCatching {
                                val p = list[page.coerceIn(list.indices)]
                                if (p.imageUrl.isNullOrEmpty()) p.imageUrl = version.source.getImageUrl(p)
                                version.source.getImage(p).use { decode(it.body.bytes()) } ?: error("Not a picture")
                            }
                        }
                    }
                }
                Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Compare sources", Modifier.weight(1f).padding(16.dp), color = Color.White, style = MaterialTheme.typography.titleMedium)
                        TextButton(::finish) { Text("Close") }
                    }
                    LazyRow(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(versions) { i, v -> FilterChip(i == picked, { picked = i }, { Text(v.label) }) }
                    }
                    val status = when {
                        versions.isEmpty() && looking -> "Looking for this chapter on your other sources"
                        versions.isEmpty() -> "No other source you use has this chapter"
                        pages?.isFailure == true || theirs?.isFailure == true -> "That one did not load. Try another"
                        theirs == null -> "Loading"
                        looking -> "Still looking for more"
                        else -> ""
                    }
                    if (status.isNotEmpty()) Text(status, Modifier.padding(16.dp), color = Color.LightGray)
                    Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("This one" to here, (version?.label ?: "") to theirs?.getOrNull()).forEach { (label, bitmap) ->
                            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(label, color = Color.White, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                Box(Modifier.weight(1f).fillMaxWidth()) {
                                    if (bitmap != null) Image(bitmap.asImageBitmap(), label, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                                }
                            }
                        }
                    }
                    if (version != null) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            TextButton({ if (page > 0) page-- }, enabled = page > 0) { Text("Previous page") }
                            Text("${page + 1}", color = Color.White)
                            TextButton({ page++ }, enabled = page < (pages?.getOrNull()?.lastIndex ?: 0)) { Text("Next page") }
                        }
                    }
                }
            }
        }
    }

    companion object {
        /** Long strip pages can be taller than a phone can draw in one picture: they are decoded smaller. */
        private fun decode(bytes: ByteArray): Bitmap? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 4096) sample *= 2
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        }

        fun open(activity: Activity, page: ReaderPage, mangaId: Long?, chapterId: Long?) {
            val stream = page.stream
            val file = File(activity.cacheDir, "compare.img")
            kotlin.concurrent.thread {
                file.delete()
                runCatching { stream?.invoke()?.use { input -> file.outputStream().use(input::copyTo) } }
                activity.runOnUiThread {
                    activity.startActivity(
                        Intent(activity, CompareActivity::class.java)
                            .putExtra("file", file.path.takeIf { file.exists() })
                            .putExtra("manga", mangaId ?: -1)
                            .putExtra("chapter", chapterId ?: -1)
                            .putExtra("page", page.index),
                    )
                }
            }
        }
    }
}

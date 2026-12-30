package app.tachiredo.desktop

import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import androidx.compose.runtime.mutableStateMapOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.koitharu.kotatsu.parsers.model.MangaChapter
import java.io.File

/** Chapters saved on this PC, one folder of pictures each. A folder counts only once its `done` file is there. */
object Downloads {
    /** Chapter url to progress text, for the ones being saved now. */
    val busy = mutableStateMapOf<String, String>()

    internal fun safe(s: String) = s.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80)

    fun folder(entry: Entry, chapter: MangaChapter) =
        File(Store.dataDir(), "downloads/${safe(entry.source)}/${safe(entry.url)}/${safe(chapter.url)}")

    /** Deletes the saved pictures of one chapter. */
    fun remove(entry: Entry, chapter: MangaChapter) { runCatching { folder(entry, chapter).deleteRecursively() } }

    /** Whether any chapter of [entry] is saved on this PC. */
    fun any(entry: Entry) = File(Store.dataDir(), "downloads/${safe(entry.source)}/${safe(entry.url)}").listFiles().orEmpty().any { File(it, "done").exists() }

    fun has(entry: Entry, chapter: MangaChapter) = File(folder(entry, chapter), "done").exists()

    /** The saved pictures as file addresses in reading order, or null when the chapter is not saved. */
    fun files(entry: Entry, chapter: MangaChapter): List<String>? {
        val dir = folder(entry, chapter)
        if (!File(dir, "done").exists()) return null
        return dir.listFiles { f -> f.name != "done" }.orEmpty().sortedBy { it.name }.map { it.toPath().toUri().toString() }
    }

    /** [bytes] as WebP when that is smaller; anything moving or unreadable stays as it is. */
    internal fun webp(bytes: ByteArray): ByteArray {
        if (bytes.size < 4 || String(bytes, 0, 3) == "GIF") return bytes
        val made = runCatching {
            Image.makeFromEncoded(bytes).use { it.encodeToData(EncodedImageFormat.WEBP, 85)?.bytes }
        }.getOrNull()
        return if (made != null && made.size < bytes.size) made else bytes
    }

    suspend fun save(entry: Entry, chapter: MangaChapter) {
        if (has(entry, chapter) || chapter.url in busy) return
        busy[chapter.url] = "starting"
        try {
            withContext(Dispatchers.IO) {
                val server = Suwayomi.isServerSource(entry.source)
                val source = if (server) null else Sources.named(entry.source) ?: error("This source is not available")
                val parser = source?.let { Sources.parser(it) }
                val pages = if (server) Suwayomi.pages(chapter) else parser!!.getPages(chapter)
                val dir = folder(entry, chapter).also { it.deleteRecursively(); it.mkdirs() }
                val gate = Semaphore((Options["dl_pages", "3"].toIntOrNull() ?: 3).coerceIn(1, 8))
                var done = 0
                coroutineScope {
                    pages.mapIndexed { n, page ->
                        async {
                            gate.withPermit {
                                val request = if (server) Request.Builder().url(page.url).build()
                                else Request.Builder().url(parser!!.getPageUrl(page)).header(SOURCE_HEADER, source!!.name).build()
                                Sources.httpClient.newCall(request).execute().use { r ->
                                    check(r.isSuccessful) { "Page ${n + 1}: ${r.code}" }
                                    val bytes = r.body.bytes()
                                    File(dir, "%04d".format(n)).writeBytes(if (Options["dl_webp", "off"] == "on") webp(bytes) else bytes)
                                }
                                busy[chapter.url] = "${++done}/${pages.size}"
                            }
                        }
                    }.awaitAll()
                }
                File(dir, "done").writeText("")
            }
        } finally {
            busy.remove(chapter.url)
        }
    }
}

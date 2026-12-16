package app.tachiredo.desktop

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.image.BufferedImage

/** Scanlator ads and credit pages the reader was told about (X in the reader). Pages that look like them are stepped over. */
internal object AdPages {
    private fun known() = Options["ad_pages", ""].split(',').mapNotNull { it.toLongOrNull() }

    fun hash(image: BufferedImage): Long? {
        val small = BufferedImage(9, 8, BufferedImage.TYPE_INT_RGB)
        small.createGraphics().apply {
            drawImage(image.getScaledInstance(9, 8, java.awt.Image.SCALE_AREA_AVERAGING), 0, 0, null)
            dispose()
        }
        return PageHash.of(IntArray(72) {
            val c = small.getRGB(it % 9, it / 9)
            ((c shr 16 and 255) * 3 + (c shr 8 and 255) * 6 + (c and 255)) / 10
        })
    }

    private suspend fun hashOf(url: String, source: String): Long? =
        withContext(Dispatchers.IO) { runCatching { hash(readPicture(Ocr.bytesOf(url, source))) }.getOrNull() }

    suspend fun mark(url: String, source: String): String {
        val hash = hashOf(url, source) ?: return "This page is too plain to recognise again"
        Options.set("ad_pages", (known() + hash).distinct().joinToString(","))
        return "Pages that look like this will be skipped"
    }

    suspend fun isAd(url: String, source: String): Boolean {
        val known = known()
        if (known.isEmpty()) return false
        return PageHash.matches(hashOf(url, source) ?: return false, known)
    }
}

/** Which way chapter numbers are shifted on another source: the offset whose middle page looks most like ours. */
internal fun bestOffset(mine: Long, theirs: Map<Int, Long>): Int {
    val (offset, hash) = theirs.minByOrNull { (offset, hash) -> PageHash.distance(mine, hash) * 16 + kotlin.math.abs(offset) } ?: return 0
    return if (PageHash.distance(mine, hash) <= 10) offset else 0
}

internal suspend fun chapterFingerprint(chapter: org.koitharu.kotatsu.parsers.model.MangaChapter): Long? = runCatching {
    withContext(Dispatchers.IO) {
        val source = Sources.named(chapter.source.name) ?: return@withContext null
        val parser = Sources.parser(source)
        val pages = parser.getPages(chapter)
        if (pages.isEmpty()) return@withContext null
        AdPages.hash(readPicture(Ocr.bytesOf(parser.getPageUrl(pages[pages.size / 2]), source.name)))
    }
}.getOrNull()

/**
 * How far [theirs] counts from [mine]: 1 when their chapter 11 is our chapter 10. Decided by looking at one chapter that
 * was read here and its neighbours there; 0 when the pictures do not say.
 */
internal suspend fun numberingOffset(
    mine: List<org.koitharu.kotatsu.parsers.model.MangaChapter>,
    theirs: List<org.koitharu.kotatsu.parsers.model.MangaChapter>,
    read: Set<String>,
): Int {
    val anchor = mine.filter { it.url in read && it.number >= 1f }.sortedBy { it.number }.let { it.getOrNull(it.size / 2) } ?: return 0
    val ours = chapterFingerprint(anchor) ?: return 0
    val found = mutableMapOf<Int, Long>()
    for (offset in listOf(0, 1, -1, 2, -2)) {
        val candidate = theirs.firstOrNull { it.number.toInt() == anchor.number.toInt() + offset } ?: continue
        val hash = chapterFingerprint(candidate) ?: continue
        found[offset] = hash
        if (PageHash.distance(ours, hash) <= 4) break
    }
    return bestOffset(ours, found)
}

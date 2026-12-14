// Ported and slimmed from Kotatsu-Redo (GPL-3.0).
package app.tachiredo.erase

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.util.Log
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.coroutines.cancellation.CancellationException

/**
 * Stands between a downloaded page and the screen, so that a remembered image is gone before any of it can be
 * drawn. Costs nothing until something has been erased. The page's own file is never changed.
 *
 * shortcut: answers are cached in memory only, so a page is looked over again after a restart, and the rest of an
 * image cut off onto the next page is not chased there.
 */
class ImageHider(val store: HiddenImages) {

    private class Scan(val newestRuleId: Long, val resolution: PageResolution)

    private val scans = LruCache<Long, Scan>(SCANS)

    suspend fun decodeLuma(image: ByteArray, withChroma: Boolean = false, withDetail: Boolean = false): PageLuma =
        withContext(Dispatchers.IO) {
            if (withDetail) detailed(image) else plain(image, withChroma)
        }

    /**
     * What is left of the page: null if it is shown as it is. Also null for anything unreadable, which the reader
     * reports in its own way.
     */
    suspend fun resolve(pageId: Long, image: ByteArray): PageMask? {
        val rules = store.rules.filter { it.pageId == null || it.pageId == pageId }
        if (rules.isEmpty()) return null
        val newest = rules.maxOf { it.id }
        val cached = scans.get(pageId)?.takeIf { scan ->
            scan.newestRuleId >= newest && scan.resolution.ruleIds.all { id -> rules.any { it.id == id } }
        }
        val resolution = cached?.resolution ?: try {
            val luma = decodeLuma(image, withDetail = rules.any { it.keypoints != null })
            withContext(Dispatchers.Default) { HiddenImageMatcher.resolve(luma, rules) }
                .also { scans.put(pageId, Scan(newest, it)) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Log.w(TAG, e)
            return null
        }
        return when (resolution) {
            is PageResolution.Visible -> null
            is PageResolution.Masked -> resolution.mask
            // Nothing but hidden images: a sliver stays in its place
            is PageResolution.Hidden -> bounds(image).let { (width, height) ->
                PageMask(width, height, listOf(SourceRegion(0, 1, width, height)), emptyList())
            }
        }
    }

    /** [image] without what [mask] leaves out, as a new picture. */
    suspend fun apply(image: ByteArray, mask: PageMask): ByteArray = withContext(Dispatchers.Default) {
        val source = checkNotNull(BitmapFactory.decodeByteArray(image, 0, image.size))
        val slices = mask.slices(0, mask.visibleHeight)
        val output = Bitmap.createBitmap(source.width, mask.visibleHeight.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(Color.WHITE)
        val paint = Paint()
        var y = 0
        slices.forEach { slice ->
            val height = slice.last - slice.first + 1
            canvas.drawBitmap(source, Rect(0, slice.first, source.width, slice.last + 1), Rect(0, y, source.width, y + height), null)
            mask.patches.forEach { patch ->
                val top = maxOf(patch.top, slice.first)
                val bottom = minOf(patch.bottom, slice.last + 1)
                if (bottom > top) {
                    // The colour just above the patch: on a page's flat background it then disappears
                    paint.color = source.getPixel(
                        patch.left.coerceIn(0, source.width - 1),
                        (patch.top - 1).coerceIn(0, source.height - 1),
                    )
                    canvas.drawRect(
                        patch.left.toFloat(),
                        (y + top - slice.first).toFloat(),
                        patch.right.toFloat(),
                        (y + bottom - slice.first).toFloat(),
                        paint,
                    )
                }
            }
            y += height
        }
        source.recycle()
        ByteArrayOutputStream().also {
            output.compress(Bitmap.CompressFormat.JPEG, 95, it)
            output.recycle()
        }.toByteArray()
    }

    /**
     * Remembers an image. Something with detail is recognised wherever it turns up; something blank only goes from
     * this page, since elsewhere it would match every other blank panel. Either way what was selected goes from this
     * page, exactly as selected.
     *
     * @return the new rule, or null if the region has no area at all
     */
    suspend fun remember(
        pageId: Long,
        image: ByteArray,
        luma: PageLuma,
        region: SourceRegion,
        mangaTitle: String?,
    ): Long? = withContext(Dispatchers.Default) {
        val shape = EraseProposer.describe(luma, region) ?: return@withContext null
        val thumbnail = runCatching { thumbnail(image, region) }.onFailure { Log.w(TAG, it) }.getOrNull()
        val keypoints = if (shape.isRecognisable) {
            runCatching { detail(image, shape.content) }.onFailure { Log.w(TAG, it) }.getOrNull()
        } else {
            null
        }
        val now = System.currentTimeMillis()
        val id = store.add(
            HiddenImage(
                hashHorizontal = shape.fingerprint?.horizontal ?: 0L,
                hashVertical = shape.fingerprint?.vertical ?: 0L,
                mean = shape.fingerprint?.mean ?: 0,
                aspect = shape.aspect,
                xStart = shape.xStart,
                xEnd = shape.xEnd,
                createdAt = now,
                mangaTitle = mangaTitle,
                thumbnail = thumbnail,
                signature = shape.signature,
                colour = shape.colour,
                keypoints = keypoints,
                pageId = if (shape.isRecognisable) null else pageId,
                yStart = shape.yStart,
                padTop = shape.padTop,
                padBottom = shape.padBottom,
                removesRows = shape.removesRows,
            ),
        )
        if (shape.isRecognisable) {
            store.add(
                HiddenImage(
                    aspect = region.height.toFloat() / region.width,
                    xStart = region.left.toFloat() / luma.sourceWidth,
                    xEnd = region.right.toFloat() / luma.sourceWidth,
                    createdAt = now,
                    pageId = pageId,
                    yStart = region.top.toFloat() / luma.sourceHeight,
                    parentId = id,
                    removesRows = shape.removesRows,
                ),
            )
        }
        scans.remove(pageId)
        id
    }

    fun forget(id: Long) {
        store.delete(id)
        scans.evictAll()
    }

    /** Whether there is enough here to act on without asking: plain images always get the borders. */
    fun isRecognisable(luma: PageLuma, region: SourceRegion): Boolean {
        val left = luma.scaleX(region.left)
        val top = luma.scaleY(region.top)
        val right = luma.scaleX(region.right)
        val bottom = luma.scaleY(region.bottom)
        if (right - left < ImageFingerprint.MIN_SIZE || bottom - top < ImageFingerprint.MIN_SIZE) return false
        return ImageFingerprint.of(luma, left, top, right, bottom).isDistinctive
    }

    private fun bounds(image: ByteArray): Pair<Int, Int> {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(image, 0, image.size, options)
        return options.outWidth to options.outHeight
    }

    private fun decode(image: ByteArray, sample: Int, config: Bitmap.Config): Bitmap {
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = config
        }
        return checkNotNull(BitmapFactory.decodeByteArray(image, 0, image.size, options))
    }

    private fun plain(image: ByteArray, withChroma: Boolean): PageLuma {
        val (sourceWidth, sourceHeight) = bounds(image)
        val bitmap = decode(image, PageLuma.sampleSizeFor(sourceWidth, sourceHeight), Bitmap.Config.RGB_565)
        val width = bitmap.width
        val height = bitmap.height
        val row = IntArray(width)
        val data = ByteArray(width * height)
        val chroma = if (withChroma) ByteArray(width * height) else null
        val colour = PageColour.Builder(width, height)
        for (y in 0 until height) {
            bitmap.getPixels(row, 0, width, 0, y, width, 1)
            val offset = y * width
            for (x in 0 until width) {
                val pixel = row[x]
                val red = pixel shr 16 and 0xFF
                val green = pixel shr 8 and 0xFF
                val blue = pixel and 0xFF
                data[offset + x] = ((77 * red + 150 * green + 29 * blue) shr 8).toByte()
                colour.add(x, y, red, green, blue)
                if (chroma != null) chroma[offset + x] = (maxOf(red, green, blue) - minOf(red, green, blue)).toByte()
            }
        }
        bitmap.recycle()
        return PageLuma(width, height, sourceWidth, sourceHeight, data, chroma, colour.build())
    }

    private fun detailed(image: ByteArray): PageLuma {
        val (sourceWidth, sourceHeight) = bounds(image)
        val sample = DetailedPageBuilder.sampleSizeFor(sourceWidth, sourceHeight)
        val bitmap = decode(image, sample, Bitmap.Config.ARGB_8888)
        val builder = DetailedPageBuilder(bitmap.width, bitmap.height, sourceWidth, sourceHeight, sample)
        val row = IntArray(bitmap.width)
        for (y in 0 until bitmap.height) {
            bitmap.getPixels(row, 0, bitmap.width, 0, y, bitmap.width, 1)
            builder.addRow(row, 0)
        }
        bitmap.recycle()
        return builder.build()
    }

    private fun region(image: ByteArray, region: SourceRegion, sample: Int): Bitmap {
        @Suppress("DEPRECATION")
        val decoder = checkNotNull(BitmapRegionDecoder.newInstance(image, 0, image.size, false))
        try {
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            val rect = Rect(region.left, region.top, region.right, region.bottom)
            return checkNotNull(decoder.decodeRegion(rect, options))
        } finally {
            decoder.recycle()
        }
    }

    /** What to find it by from now on, from the picture at its full size. */
    private fun detail(image: ByteArray, region: SourceRegion): ByteArray {
        var sample = 1
        while (region.width / (sample * 2) >= PageDetail.MAX_WIDTH) sample *= 2
        val bitmap = region(image, region, sample)
        val row = IntArray(bitmap.width)
        return RuleDetail.ofRows(bitmap.width, bitmap.height, region.width, region.height) { y ->
            bitmap.getPixels(row, 0, bitmap.width, 0, y, bitmap.width, 1)
            row
        }.encode().also { bitmap.recycle() }
    }

    private fun thumbnail(image: ByteArray, region: SourceRegion): ByteArray {
        var sample = 1
        while (region.width / (sample * 2) >= THUMBNAIL_WIDTH) sample *= 2
        val bitmap = region(image, region, sample)
        return ByteArrayOutputStream().also {
            bitmap.compress(Bitmap.CompressFormat.JPEG, 80, it)
            bitmap.recycle()
        }.toByteArray()
    }

    private companion object {
        const val TAG = "ImageHider"
        const val SCANS = 500
        const val THUMBNAIL_WIDTH = 240
    }
}

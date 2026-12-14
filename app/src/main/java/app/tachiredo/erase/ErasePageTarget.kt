// Ported from Kotatsu-Redo (GPL-3.0).
package app.tachiredo.erase

import android.graphics.Matrix
import android.graphics.PointF
import android.view.View
import com.davemorrissey.labs.subscaleview.SubsamplingScaleImageView
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/**
 * One page on screen, and the way between screen pixels and that page's source pixels.
 *
 * Webtoon zoom scales the image's parent, so the path is walked view by view. A page with something already
 * hidden shows a shorter picture than the original, which [shown] accounts for.
 */
class ErasePageTarget(private val view: SubsamplingScaleImageView, private val shown: ShownImage) {

    val pageId: Long get() = shown.pageId

    /** The whole picture, without anything left out. */
    val image: ByteArray get() = shown.original

    private val point = FloatArray(2)
    private val inverse = Matrix()

    fun screenToSource(rawX: Float, rawY: Float): PointF? {
        point[0] = rawX
        point[1] = rawY
        screenToLocal(view)
        val source = view.viewToSourceCoord(point[0], point[1]) ?: return null
        shown.mask?.let { source.y = it.toSource(source.y.toInt()).toFloat() }
        return source
    }

    fun sourceToScreen(sourceX: Float, sourceY: Float): PointF? {
        val visibleY = shown.mask?.toVisible(sourceY.toInt())?.toFloat() ?: sourceY
        val local = view.sourceToViewCoord(sourceX, visibleY) ?: return null
        point[0] = local.x
        point[1] = local.y
        localToScreen(view)
        return PointF(point[0], point[1])
    }

    /** The region in source pixels between two screen corners, kept within the image. */
    fun screenToRegion(left: Float, top: Float, right: Float, bottom: Float, width: Int, height: Int): SourceRegion? {
        val start = screenToSource(left, top) ?: return null
        val end = screenToSource(right, bottom) ?: return null
        val regionLeft = minOf(start.x, end.x).toInt().coerceIn(0, width)
        val regionTop = minOf(start.y, end.y).toInt().coerceIn(0, height)
        return SourceRegion(
            left = regionLeft,
            top = regionTop,
            right = maxOf(start.x, end.x).toInt().coerceIn(regionLeft, width),
            bottom = maxOf(start.y, end.y).toInt().coerceIn(regionTop, height),
        )
    }

    /** Waits for the page to be shown again without the image, so that it never shows through the wipe. */
    suspend fun awaitErased() {
        withTimeoutOrNull(MAX_APPLY_WAIT_MS) {
            val host = view.parent as? View ?: return@withTimeoutOrNull
            while (host.shownImage === shown || !view.isReady) delay(50)
        }
    }

    private fun screenToLocal(target: View) {
        val parent = target.parent as? View
        if (parent == null) {
            val location = IntArray(2)
            target.getLocationOnScreen(location)
            point[0] -= location[0]
            point[1] -= location[1]
            return
        }
        screenToLocal(parent)
        point[0] += parent.scrollX - target.left
        point[1] += parent.scrollY - target.top
        val matrix = target.matrix
        if (!matrix.isIdentity && matrix.invert(inverse)) inverse.mapPoints(point)
    }

    private fun localToScreen(target: View) {
        val parent = target.parent as? View
        if (parent == null) {
            val location = IntArray(2)
            target.getLocationOnScreen(location)
            point[0] += location[0]
            point[1] += location[1]
            return
        }
        val matrix = target.matrix
        if (!matrix.isIdentity) matrix.mapPoints(point)
        point[0] += target.left - parent.scrollX
        point[1] += target.top - parent.scrollY
        localToScreen(parent)
    }

    private companion object {
        /** Touches are held for this long at most: the reader should never be left unable to scroll. */
        const val MAX_APPLY_WAIT_MS = 1500L
    }
}

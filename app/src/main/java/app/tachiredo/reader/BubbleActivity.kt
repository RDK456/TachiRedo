package app.tachiredo.reader

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import app.tachiredo.shared.Bubbles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import androidx.compose.ui.graphics.Color as UiColor

/**
 * A page whose speech bubbles pop out of it, larger, where they are. A tap on the popped bubble goes on to
 * the next one in reading order; a tap elsewhere puts it back.
 */
class BubbleActivity : ComponentActivity() {
    private class Popped(val index: Int, val shape: Bubbles.Shape, val image: ImageBitmap)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bitmap = decode(intent.getStringExtra("file")) ?: return finish()
        val rtl = intent.getBooleanExtra("rtl", true)
        // Looked for right away and off the main thread, so the first tap finds them ready
        val looked = lifecycleScope.async(Dispatchers.Default) {
            Bubbles.of(bitmap.width, bitmap.height, rtl) { y, into -> bitmap.getPixels(into, 0, bitmap.width, 0, y, bitmap.width, 1) }.also { it.all }
        }
        val width = bitmap.width.coerceAtMost(600)
        val factor = bitmap.width / width.toFloat()
        suspend fun popped(shape: Bubbles.Shape) = withContext(Dispatchers.Default) {
            Popped(looked.await().all.indexOf(shape), shape, cut(bitmap, shape, factor).asImageBitmap())
        }
        setContent {
            var bubble by remember { mutableStateOf<Popped?>(null) }
            var closing by remember { mutableStateOf(false) }
            val grown = remember { Animatable(0f) }
            val scroll = rememberScrollState()
            val scope = rememberCoroutineScope()
            val density = LocalDensity.current
            LaunchedEffect(bubble, closing) {
                if (bubble == null) return@LaunchedEffect
                if (closing) {
                    grown.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
                    bubble = null
                    closing = false
                } else {
                    grown.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow))
                }
            }
            suspend fun show(next: Popped) {
                grown.snapTo(0f)
                closing = false
                bubble = next
            }
            BoxWithConstraints(Modifier.fillMaxSize().background(UiColor.Black).safeDrawingPadding()) {
                val viewWidth = constraints.maxWidth.toFloat()
                val viewHeight = constraints.maxHeight.toFloat()
                // A page fits whole on the screen; a long strip fills the width and scrolls, so it stays big enough to tap
                val shown = if (bitmap.height > bitmap.width * 3) viewWidth else minOf(viewWidth, viewHeight * bitmap.width / bitmap.height)
                val margin = (viewWidth - shown) / 2
                // Screen pixels for one pixel of the shrunk page
                val unit = shown / width
                // The page fills the width and scrolls, so a long strip stays big enough to tap a bubble on
                Image(
                    bitmap.asImageBitmap(),
                    "Page",
                    Modifier.align(Alignment.Center).width(with(androidx.compose.ui.platform.LocalDensity.current) { shown.toDp() }).verticalScroll(scroll).pointerInput(unit) {
                        detectTapGestures { tap ->
                            scope.launch {
                                val found = withContext(Dispatchers.Default) { looked.await().find((tap.x / unit).toInt(), (tap.y / unit).toInt()) }
                                if (found == null || found.box == bubble?.shape?.box) closing = true else show(popped(found))
                            }
                        }
                    },
                    contentScale = ContentScale.FillWidth,
                )
                bubble?.let { now ->
                    val box = now.shape.box
                    val w = box.width * unit
                    val h = box.height * unit
                    // Up to two and a half times, never past the screen
                    val target = minOf(2.5f, viewWidth * 0.94f / w, viewHeight * 0.7f / h).coerceAtLeast(1.1f)
                    val x = margin + box.left * unit
                    // A page shorter than the screen sits in its middle
                    val y = maxOf(0f, (viewHeight - shown * bitmap.height / bitmap.width) / 2) + box.top * unit - scroll.value
                    fun inside(center: Float, size: Float, view: Float) =
                        if (size >= view) view / 2 else center.coerceIn(size / 2, view - size / 2)
                    val cx = inside(x + w / 2, w * target, viewWidth)
                    val cy = inside(y + h / 2, h * target, viewHeight)
                    Box(Modifier.fillMaxSize().background(UiColor.Black.copy(alpha = (0.35f * grown.value).coerceIn(0f, 1f))))
                    Box(
                        Modifier
                            .offset { IntOffset(x.toInt(), y.toInt()) }
                            .size(with(density) { w.toDp() }, with(density) { h.toDp() })
                            .graphicsLayer {
                                val p = grown.value
                                scaleX = 1f + (target - 1f) * p
                                scaleY = scaleX
                                translationX = (cx - (x + w / 2)) * p
                                translationY = (cy - (y + h / 2)) * p
                            }
                            .pointerInput(now) {
                                detectTapGestures {
                                    scope.launch {
                                        val next = looked.await().all.getOrNull(now.index + 1)?.takeIf { now.index >= 0 }
                                        if (next == null) {
                                            closing = true
                                        } else {
                                            launch { scroll.animateScrollTo(((next.box.top + next.box.height / 2) * unit - viewHeight / 2).toInt()) }
                                            show(popped(next))
                                        }
                                    }
                                }
                            },
                    ) {
                        // The bubble's own shape, darkened and set a little lower, is its shadow
                        Image(now.image, null, Modifier.fillMaxSize().offset(y = 3.dp), colorFilter = ColorFilter.tint(UiColor.Black.copy(alpha = 0.45f)), contentScale = ContentScale.FillBounds)
                        Image(now.image, "Speech bubble", Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                    }
                }
                TextButton(::finish, Modifier.align(Alignment.TopEnd)) { Text("Close") }
            }
        }
    }

    /** The bubble cut out of the full page, everything around it see-through. */
    private fun cut(page: Bitmap, shape: Bubbles.Shape, factor: Float): Bitmap {
        val box = shape.box
        val from = Rect(
            (box.left * factor).toInt(),
            (box.top * factor).toInt(),
            (box.right * factor).toInt().coerceAtMost(page.width),
            (box.bottom * factor).toInt().coerceAtMost(page.height),
        )
        val out = Bitmap.createBitmap(from.width().coerceAtLeast(1), from.height().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val to = Rect(0, 0, out.width, out.height)
        canvas.drawBitmap(page, from, to, Paint(Paint.FILTER_BITMAP_FLAG))
        val colors = IntArray(shape.mask.size) { if (shape.mask[it]) Color.BLACK else Color.TRANSPARENT }
        val mask = Bitmap.createBitmap(colors, box.width, box.height, Bitmap.Config.ARGB_8888)
        // Stretched with filtering, so the cut edge is smooth
        canvas.drawBitmap(mask, null, to, Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) })
        return out
    }

    private fun decode(path: String?): Bitmap? {
        path ?: return null
        if (!File(path).exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        var sample = 1
        while (bounds.outWidth / sample > 2160 || bounds.outHeight / sample > 8192) sample *= 2
        return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
    }
}

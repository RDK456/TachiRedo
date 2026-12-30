package app.tachiredo.desktop

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.input.key.onKeyEvent
import app.tachiredo.shared.Bubbles
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.input.key.Key
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.image.BufferedImage
import javax.imageio.ImageIO

private fun decode(bytes: ByteArray): BufferedImage =
    ImageIO.read(bytes.inputStream()) ?: run {
        val png = org.jetbrains.skia.Image.makeFromEncoded(bytes).encodeToData(org.jetbrains.skia.EncodedImageFormat.PNG)!!.bytes
        ImageIO.read(png.inputStream())
    }

private fun BufferedImage.compose(): ImageBitmap {
    val out = java.io.ByteArrayOutputStream()
    ImageIO.write(this, "png", out)
    return org.jetbrains.skia.Image.makeFromEncoded(out.toByteArray()).toComposeImageBitmap()
}

/** A page shrunk for looking for bubbles. */
private class Shrunk(private val image: BufferedImage) {
    // Never larger than the page itself, or a sliver of a picture asks for gigabytes
    val width = image.width.coerceAtMost(600)
    val factor = image.width / width.toFloat()
    val height = (image.height / factor).toInt().coerceAtLeast(1)
    fun light(x: Int, y: Int): Boolean {
        val c = image.getRGB((x * factor).toInt().coerceAtMost(image.width - 1), (y * factor).toInt().coerceAtMost(image.height - 1))
        return (c shr 16 and 255) + (c shr 8 and 255) + (c and 255) > 600
    }
}

/** The bubble cut out of the full page, everything around it see-through. */
private fun cut(image: BufferedImage, shape: Bubbles.Shape, factor: Float): BufferedImage {
    val box = shape.box
    val left = (box.left * factor).toInt()
    val top = (box.top * factor).toInt()
    val w = ((box.right * factor).toInt().coerceAtMost(image.width) - left).coerceAtLeast(1)
    val h = ((box.bottom * factor).toInt().coerceAtMost(image.height) - top).coerceAtLeast(1)
    val mask = BufferedImage(box.width, box.height, BufferedImage.TYPE_INT_ARGB)
    shape.mask.forEachIndexed { i, on -> if (on) mask.setRGB(i % box.width, i / box.width, -0x1000000) }
    val out = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
    val g = out.createGraphics()
    g.drawImage(image.getSubimage(left, top, w, h), 0, 0, null)
    // Stretched with filtering, so the cut edge is smooth
    g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR)
    g.composite = java.awt.AlphaComposite.DstIn
    g.drawImage(mask, 0, 0, w, h, null)
    g.dispose()
    return out
}

internal fun bubbleAt(image: BufferedImage, x: Float, y: Float): BufferedImage? {
    val page = Shrunk(image)
    val shape = Bubbles.find(page.width, page.height, (x / page.factor).toInt(), (y / page.factor).toInt(), page::light) ?: return null
    return cut(image, shape, page.factor)
}

private class Popped(val index: Int, val shape: Bubbles.Shape, val image: ImageBitmap)

/**
 * The open page, on which a click on a speech bubble pops it out larger where it is. A click on the popped
 * bubble, the space bar or an arrow goes on to the next one; a click elsewhere or Esc puts it back.
 */
@Composable
internal fun BubbleZoom(url: String?, source: String, close: () -> Unit) {
    val picture by produceState<Pair<BufferedImage, ImageBitmap>?>(null, url) {
        if (url != null) value = withContext(Dispatchers.IO) { runCatching { decode(Ocr.bytesOf(url, source)).let { it to it.compose() } }.getOrNull() }
    }
    var bubble by remember(url) { mutableStateOf<Popped?>(null) }
    var closing by remember(url) { mutableStateOf(false) }
    val grown = remember { Animatable(0f) }
    val scroll = androidx.compose.foundation.rememberScrollState()
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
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
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val now = picture
        if (now == null) {
            Text("Loading the page…", Modifier.align(Alignment.Center), color = Color.White)
        } else {
            val image = now.first
            val viewWidth = constraints.maxWidth.toFloat()
            val viewHeight = constraints.maxHeight.toFloat()
            val page = remember(image) { Shrunk(image) }
            // Looked for once, on the first click that needs the order
            val ordered = remember(image) { lazy { Bubbles.all(page.width, page.height, Reading.mode == ReadingMode.RIGHT_TO_LEFT, page::light) } }
            // A page fits whole on the screen; a long strip fills the width and scrolls, so it stays big enough to tap
            val shown = if (image.height > image.width * 3) viewWidth else minOf(viewWidth, viewHeight * image.width / image.height)
            val margin = (viewWidth - shown) / 2
            // Screen pixels for one pixel of the shrunk page
            val unit = shown / page.width
            fun show(shape: Bubbles.Shape) = scope.launch {
                val next = Popped(ordered.value.indexOfFirst { it.box == shape.box }, shape, cut(image, shape, page.factor).compose())
                grown.snapTo(0f)
                closing = false
                bubble = next
            }
            fun step(by: Int) {
                val list = ordered.value
                val at = bubble?.index ?: -1
                val next = list.getOrNull(if (bubble == null) 0 else if (at < 0) list.size else at + by)
                if (next == null) {
                    closing = true
                } else {
                    scope.launch { scroll.animateScrollTo(((next.box.top + next.box.height / 2) * unit - viewHeight / 2).toInt()) }
                    show(next)
                }
            }
            Box(
                Modifier.fillMaxSize().focusRequester(focus).focusable().onKeyEvent {
                    if (it.type != KeyEventType.KeyDown) return@onKeyEvent false
                    when (it.key) {
                        Key.Spacebar, Key.DirectionDown, Key.DirectionRight -> { step(1); true }
                        Key.DirectionUp, Key.DirectionLeft -> { step(-1); true }
                        Key.Escape -> { if (bubble != null) closing = true else close(); true }
                        else -> false
                    }
                },
            ) {
                // The page fills the width and scrolls, so a long strip stays big enough to click a bubble on
                Image(
                    now.second, "Page",
                    Modifier.align(Alignment.Center).width(with(androidx.compose.ui.platform.LocalDensity.current) { shown.toDp() }).verticalScroll(scroll).pointerInput(now, unit) {
                        detectTapGestures { tap ->
                            val found = Bubbles.find(page.width, page.height, (tap.x / unit).toInt(), (tap.y / unit).toInt(), page::light)
                            if (found == null || found.box == bubble?.shape?.box) closing = true else show(found)
                        }
                    },
                    contentScale = ContentScale.FillWidth,
                )
                bubble?.let { popped ->
                    val box = popped.shape.box
                    val w = box.width * unit
                    val h = box.height * unit
                    // Up to two and a half times, never past the window
                    val target = minOf(2.5f, viewWidth * 0.9f / w, viewHeight * 0.8f / h).coerceAtLeast(1.1f)
                    val x = margin + box.left * unit
                    // A page shorter than the screen sits in its middle
                    val y = maxOf(0f, (viewHeight - shown * image.height / image.width) / 2) + box.top * unit - scroll.value
                    fun inside(center: Float, size: Float, view: Float) = if (size >= view) view / 2 else center.coerceIn(size / 2, view - size / 2)
                    val cx = inside(x + w / 2, w * target, viewWidth)
                    val cy = inside(y + h / 2, h * target, viewHeight)
                    val density = androidx.compose.ui.platform.LocalDensity.current
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = (0.35f * grown.value).coerceIn(0f, 1f))))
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
                            .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { step(1) },
                    ) {
                        // The bubble's own shape, darkened and set a little lower, is its shadow
                        Image(popped.image, null, Modifier.fillMaxSize().offset(y = 3.dp), colorFilter = ColorFilter.tint(Color.Black.copy(alpha = 0.45f)), contentScale = ContentScale.FillBounds)
                        Image(popped.image, "Speech bubble", Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                    }
                }
            }
        }
        TextButton(close, Modifier.align(Alignment.TopEnd).padding(12.dp)) { Text("Close (click a bubble to zoom)") }
    }
}

/** Every page of the chapter in a row of previews; a click goes to the page. */
@Composable
internal fun PageStrip(count: Int, current: Int, source: String, url: @Composable (Int) -> String?, goTo: (Int) -> Unit, close: () -> Unit) {
    val focus = androidx.compose.runtime.remember { FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        modifier = Modifier.onPreviewKeyEvent { e ->
            val again = e.type == KeyEventType.KeyDown && e.key == Key.P
            if (again) close()
            again
        }.focusRequester(focus).focusable(),
        onDismissRequest = close,
        title = { Text("Pages") },
        confirmButton = { TextButton(close) { Text("Close") } },
        text = {
            LazyRow(Modifier.fillMaxWidth().height(260.dp), rememberLazyListState(current)) {
                items(count) { n ->
                    Box(
                        Modifier.padding(end = 8.dp).width(150.dp).height(250.dp).clip(RoundedCornerShape(10.dp))
                            .background(if (n == current) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer)
                            .clickable { goTo(n); close() },
                    ) {
                        url(n)?.let { Picture(it, source, Modifier.fillMaxSize().padding(3.dp)) }
                        Text("${n + 1}", Modifier.align(Alignment.BottomEnd).background(Color.Black.copy(alpha = 0.65f)).padding(horizontal = 8.dp, vertical = 2.dp), color = Color.White)
                    }
                }
            }
        },
    )
}

/** Auto-scroll for the scrolling reader, in pixels a second, remembered per title. 0 is off. */
internal object AutoScroll {
    fun next(current: Int, key: Char, saved: Int): Int = when (key) {
        'a' -> if (current > 0) 0 else saved.takeIf { it > 0 } ?: 80
        '+' -> if (current > 0) (current + 20).coerceAtMost(600) else current
        '-' -> if (current > 0) (current - 20).coerceAtLeast(20) else current
        else -> current
    }
}

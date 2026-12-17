package app.tachiredo.desktop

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

/** The box of the bubble at ([x], [y]) in the picture's own pixels, cut out of it. */
internal fun bubbleAt(image: BufferedImage, x: Float, y: Float): BufferedImage? {
    val factor = image.width / 400f
    val w = 400
    val h = (image.height / factor).toInt().coerceAtLeast(1)
    val box = Bubbles.find(w, h, (x / factor).toInt(), (y / factor).toInt()) { px, py ->
        val c = image.getRGB((px * factor).toInt().coerceAtMost(image.width - 1), (py * factor).toInt().coerceAtMost(image.height - 1))
        (c shr 16 and 255) + (c shr 8 and 255) + (c and 255) > 660
    } ?: return null
    val left = ((box.left - 4) * factor).toInt().coerceIn(0, image.width - 1)
    val top = ((box.top - 4) * factor).toInt().coerceIn(0, image.height - 1)
    val right = ((box.right + 4) * factor).toInt().coerceIn(left + 1, image.width)
    val bottom = ((box.bottom + 4) * factor).toInt().coerceIn(top + 1, image.height)
    return image.getSubimage(left, top, right - left, bottom - top)
}

/** The open page, on which a click on a speech bubble shows the bubble large. */
@Composable
internal fun BubbleZoom(url: String?, source: String, close: () -> Unit) {
    val picture by produceState<Pair<BufferedImage, ImageBitmap>?>(null, url) {
        if (url != null) value = withContext(Dispatchers.IO) { runCatching { decode(Ocr.bytesOf(url, source)).let { it to it.compose() } }.getOrNull() }
    }
    var bubble by remember(url) { mutableStateOf<ImageBitmap?>(null) }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        val now = picture
        if (now == null) Text("Loading the page…", Modifier.align(Alignment.Center), color = Color.White)
        else Image(
            now.second, "Page",
            // The page fills the width and scrolls, so a long strip stays big enough to click a bubble on
            Modifier.fillMaxWidth().verticalScroll(androidx.compose.foundation.rememberScrollState()).pointerInput(now) {
                detectTapGestures { tap ->
                    val image = now.first
                    val scale = size.width / image.width.toFloat()
                    bubble = if (bubble != null) null else bubbleAt(image, tap.x / scale, tap.y / scale)?.compose()
                }
            },
            contentScale = ContentScale.FillWidth,
        )
        bubble?.let {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.75f)).clickable { bubble = null }) {
                Image(it, "Speech bubble", Modifier.fillMaxSize().padding(60.dp), contentScale = ContentScale.Fit)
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

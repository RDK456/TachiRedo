package app.tachiredo.reader

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import java.io.File
import androidx.compose.ui.graphics.Color as UiColor

/** A page whose speech bubbles open large when tapped. */
class BubbleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bitmap = decode(intent.getStringExtra("file")) ?: return finish()
        val factor = bitmap.width / 400f
        val small = Bitmap.createScaledBitmap(bitmap, 400, (bitmap.height / factor).toInt().coerceAtLeast(1), true)
        fun light(x: Int, y: Int): Boolean {
            val c = small.getPixel(x, y)
            return Color.red(c) + Color.green(c) + Color.blue(c) > 660
        }
        setContent {
            var bubble by remember { mutableStateOf<Bitmap?>(null) }
            Box(Modifier.fillMaxSize().background(UiColor.Black).safeDrawingPadding()) {
                // The page fills the width and scrolls, so a long strip stays big enough to tap a bubble on
                Image(
                    bitmap.asImageBitmap(),
                    "Page",
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).pointerInput(Unit) {
                        detectTapGestures { tap ->
                            if (bubble != null) {
                                bubble = null
                                return@detectTapGestures
                            }
                            val scale = size.width / bitmap.width.toFloat()
                            val x = tap.x / scale
                            val y = tap.y / scale
                            val box = Bubbles.find(small.width, small.height, (x / factor).toInt(), (y / factor).toInt(), ::light)
                                ?: return@detectTapGestures
                            val left = ((box.left - 4) * factor).toInt().coerceIn(0, bitmap.width - 1)
                            val top = ((box.top - 4) * factor).toInt().coerceIn(0, bitmap.height - 1)
                            val right = ((box.right + 4) * factor).toInt().coerceIn(left + 1, bitmap.width)
                            val bottom = ((box.bottom + 4) * factor).toInt().coerceIn(top + 1, bitmap.height)
                            bubble = Bitmap.createBitmap(bitmap, left, top, right - left, bottom - top)
                        }
                    },
                    contentScale = ContentScale.FillWidth,
                )
                bubble?.let {
                    Box(
                        Modifier.fillMaxSize().background(UiColor.Black.copy(alpha = 0.75f)).pointerInput(Unit) {
                            detectTapGestures { bubble = null }
                        },
                    ) {
                        Image(it.asImageBitmap(), "Speech bubble", Modifier.fillMaxSize().padding(16.dp), contentScale = ContentScale.Fit)
                    }
                }
                TextButton(::finish, Modifier.align(Alignment.TopEnd)) { Text("Close") }
            }
        }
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

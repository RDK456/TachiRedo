package app.tachiredo.reader

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import eu.kanade.tachiyomi.ui.reader.viewer.pager.L2RPagerViewer
import eu.kanade.tachiyomi.util.storage.getUriCompat
import eu.kanade.tachiyomi.util.system.toast
import java.io.File
import kotlin.concurrent.thread

object PageTools {
    private fun copy(activity: Activity, page: ReaderPage, name: String, then: (File) -> Unit) {
        val stream = page.stream
        if (stream == null) {
            activity.toast("The page has not loaded yet")
            return
        }
        thread {
            val file = File(activity.cacheDir, "shared_image/$name").apply { parentFile?.mkdirs() }
            val done = runCatching {
                stream().use { input -> file.outputStream().use(input::copyTo) }
            }.isSuccess
            activity.runOnUiThread { if (done) then(file) else activity.toast("Could not read the page") }
        }
    }

    /** Hands the page to Google Lens, which reads and translates the text on it; any other app can be picked if Lens is absent. */
    fun translate(activity: Activity, page: ReaderPage) = copy(activity, page, "translate.jpg") { file ->
        val send = Intent(Intent.ACTION_SEND)
            .setType("image/*")
            .putExtra(Intent.EXTRA_STREAM, file.getUriCompat(activity))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        runCatching { activity.startActivity(Intent(send).setPackage("com.google.ar.lens")) }
            .recoverCatching { activity.startActivity(Intent(send).setPackage("com.google.android.googlequicksearchbox")) }
            .recoverCatching { activity.startActivity(Intent.createChooser(send, "Translate with")) }
    }

    fun bubbles(activity: Activity, page: ReaderPage) = copy(activity, page, "bubbles.img") { file ->
        // Bubbles are stepped through in the order the reader reads
        val rtl = (activity as? ReaderActivity)?.viewModel?.state?.value?.viewer !is L2RPagerViewer
        activity.startActivity(Intent(activity, BubbleActivity::class.java).putExtra("file", file.path).putExtra("rtl", rtl))
    }

    fun quote(activity: Activity, page: ReaderPage, title: String) = copy(activity, page, "quote.img") { file ->
        QuoteCard.make(activity, file, title)
    }

    fun panels(activity: Activity, page: ReaderPage) = copy(activity, page, "panels.img") { file ->
        activity.startActivity(Intent(activity, PanelActivity::class.java).putExtra("file", file.path))
    }
}

/** One page read panel by panel: a tap shows the next panel, and the last tap closes. */
class PanelActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bitmap = decode(intent.getStringExtra("file")) ?: return finish()
        val small = Bitmap.createScaledBitmap(bitmap, 360, (360L * bitmap.height / bitmap.width).toInt().coerceAtLeast(1), true)
        fun light(c: Int) = Color.red(c) + Color.green(c) + Color.blue(c)
        val dark = light(small.getPixel(0, 0)) < 180
        fun find(rtl: Boolean) = Panels.find(small.width, small.height, rtl) { x, y ->
            val v = light(small.getPixel(x, y))
            if (dark) v < 90 else v > 690
        }
        setContent {
            var rtl by remember { mutableStateOf(true) }
            var at by remember { mutableIntStateOf(0) }
            val panels = remember(rtl) { find(rtl) }
            val panel = panels[at.coerceIn(panels.indices)]
            val crop = remember(panel) {
                val f = bitmap.width / 360f
                val left = (panel.left * f).toInt()
                val top = (panel.top * f).toInt()
                Bitmap.createBitmap(
                    bitmap,
                    left,
                    top,
                    ((panel.right * f).toInt().coerceAtMost(bitmap.width) - left).coerceAtLeast(1),
                    ((panel.bottom * f).toInt().coerceAtMost(bitmap.height) - top).coerceAtLeast(1),
                ).asImageBitmap()
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .background(androidx.compose.ui.graphics.Color.Black)
                    .clickable { if (at >= panels.lastIndex) finish() else at++ }
                    .safeDrawingPadding(),
            ) {
                Image(crop, "Panel ${at + 1}", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                TextButton({
                    rtl = !rtl
                    at = 0
                }, Modifier.align(Alignment.TopEnd)) { Text(if (rtl) "Right to left" else "Left to right") }
                if (at > 0) TextButton({ at-- }, Modifier.align(Alignment.BottomStart)) { Text("Back") }
                Text(
                    "${at + 1} / ${panels.size}",
                    Modifier.align(Alignment.BottomCenter),
                    color = androidx.compose.ui.graphics.Color.White,
                )
            }
        }
    }

    private fun decode(path: String?): Bitmap? {
        path ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        var sample = 1
        while (bounds.outWidth / sample > 2160 || bounds.outHeight / sample > 8192) sample *= 2
        return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
    }
}

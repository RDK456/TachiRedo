package app.tachiredo.reader

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.widget.EditText
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import eu.kanade.tachiyomi.util.storage.getUriCompat
import eu.kanade.tachiyomi.util.system.toShareIntent
import eu.kanade.tachiyomi.util.system.toast
import java.io.File
import kotlin.concurrent.thread

/** A page with a line of text under it, as one picture to share. */
object QuoteCard {
    fun make(activity: Activity, file: File, title: String) {
        val input = EditText(activity).apply { hint = "The line you want to keep" }
        MaterialAlertDialogBuilder(activity)
            .setTitle("Quote card")
            .setView(input)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton("Share") { _, _ ->
                thread {
                    val card = runCatching { draw(activity, file, input.text.toString(), title) }.getOrNull()
                    activity.runOnUiThread {
                        if (card == null) {
                            activity.toast("This page could not be made into a card")
                        } else {
                            activity.startActivity(card.getUriCompat(activity).toShareIntent(activity, type = "image/png"))
                        }
                    }
                }
            }
            .show()
    }

    private fun draw(activity: Activity, file: File, quote: String, title: String): File {
        val width = 1080
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        var sample = 1
        while (bounds.outWidth / sample > 2160) sample *= 2
        val page = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
        // A long strip keeps its top part
        val pageHeight = (page.height * width.toFloat() / page.width).toInt().coerceAtMost(1620)
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 46f
        }
        val text = listOf(quote.trim(), title).filter { it.isNotEmpty() }.joinToString("\n\n")
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width - 120)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .build()
        val out = Bitmap.createBitmap(width, pageHeight + layout.height + 120, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.rgb(16, 16, 20))
        val srcHeight = (pageHeight * page.width / width.toFloat()).toInt().coerceAtMost(page.height)
        canvas.drawBitmap(page, Rect(0, 0, page.width, srcHeight), Rect(0, 0, width, pageHeight), null)
        canvas.translate(60f, pageHeight + 60f)
        layout.draw(canvas)
        val dir = File(activity.cacheDir, "shared_image").apply { mkdirs() }
        return File(dir, "quote-card.png").also { f -> f.outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }
}

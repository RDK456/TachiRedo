package app.tachiredo.reader

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.ImageView
import android.widget.TextView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import kotlin.concurrent.thread

/** Every page of the chapter as a grid of previews; a tap goes to the page. Pages not loaded yet show their number. */
object PageGrid {
    fun show(activity: Activity, pages: List<ReaderPage>, current: Int, goTo: (Int) -> Unit) {
        val density = activity.resources.displayMetrics.density
        val cell = (150 * density).toInt()
        val grid = GridView(activity).apply {
            numColumns = 3
            verticalSpacing = (6 * density).toInt()
            horizontalSpacing = (6 * density).toInt()
            setPadding((12 * density).toInt(), (12 * density).toInt(), (12 * density).toInt(), 0)
        }
        grid.adapter = object : BaseAdapter() {
            override fun getCount() = pages.size
            override fun getItem(position: Int) = pages[position]
            override fun getItemId(position: Int) = position.toLong()
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val frame = FrameLayout(activity)
                frame.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, cell)
                frame.setBackgroundColor(Color.argb(40, 128, 128, 128))
                val image = ImageView(activity).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
                frame.addView(image, FrameLayout.LayoutParams(-1, -1))
                val label = TextView(activity).apply {
                    text = "${position + 1}"
                    setTextColor(Color.WHITE)
                    setBackgroundColor(Color.argb(160, 0, 0, 0))
                    setPadding(12, 4, 12, 4)
                }
                frame.addView(label, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END))
                pages[position].stream?.let { stream ->
                    thread {
                        val bitmap: Bitmap? = runCatching {
                            stream().use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = 8 }) }
                        }.getOrNull()
                        if (bitmap != null) image.post { image.setImageBitmap(bitmap) }
                    }
                }
                return frame
            }
        }
        val dialog = MaterialAlertDialogBuilder(activity)
            .setTitle("Pages")
            .setView(grid)
            .setNegativeButton(android.R.string.cancel, null)
            .show()
        grid.setSelection(current)
        grid.setOnItemClickListener { _, _, position, _ ->
            dialog.dismiss()
            goTo(position)
        }
    }
}

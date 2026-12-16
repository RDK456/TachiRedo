package app.tachiredo.reader

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.lifecycle.lifecycleScope
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.launch
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.util.lang.withIOContext
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Scanlator ads and credit pages the reader was told about. Pages that look like them are stepped over. */
object AdPages {
    private val preference: Preference<Set<String>>
        get() = Injekt.get<PreferenceStore>().getStringSet("tachiredo_ad_pages", emptySet())
    private var last: Pair<Any, Int>? = null

    private fun hash(page: ReaderPage): Long? = runCatching {
        val stream = page.stream ?: return null
        val bitmap = stream().use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = 8 }) }
            ?: return null
        val small = Bitmap.createScaledBitmap(bitmap, 9, 8, true)
        PageHash.of(
            IntArray(72) {
                val c = small.getPixel(it % 9, it / 9)
                (Color.red(c) * 3 + Color.green(c) * 6 + Color.blue(c)) / 10
            },
        )
    }.getOrNull()

    fun mark(activity: ReaderActivity, page: ReaderPage) {
        activity.lifecycleScope.launch {
            val hash = withIOContext { hash(page) }
            if (hash == null) {
                activity.toast("This page is too plain to recognise again")
            } else {
                preference.set(preference.get() + hash.toString())
                activity.toast("Pages that look like this will be skipped")
            }
        }
    }

    fun forgetAll() = preference.delete()

    fun count() = preference.get().size

    /** Steps over [page] in the direction of travel when it is a known ad. */
    fun check(activity: ReaderActivity, page: ReaderPage, goTo: (Int) -> Unit) {
        val previous = last
        last = page.chapter to page.index
        val known = preference.get().mapNotNull { it.toLongOrNull() }
        if (known.isEmpty()) return
        // Only a page reached by turning to it: opening a chapter on one stays put
        if (previous == null || previous.first != page.chapter || kotlin.math.abs(page.index - previous.second) != 1) return
        val target = page.index + (page.index - previous.second)
        if (target !in page.chapter.pages.orEmpty().indices) return
        activity.lifecycleScope.launch {
            val hash = withIOContext { hash(page) } ?: return@launch
            if (PageHash.matches(hash, known) && last == page.chapter to page.index) goTo(target)
        }
    }
}

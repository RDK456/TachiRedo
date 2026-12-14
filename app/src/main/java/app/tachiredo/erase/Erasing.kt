package app.tachiredo.erase

import android.app.Application
import android.view.View
import android.view.ViewGroup
import eu.kanade.tachiyomi.R
import okio.Buffer
import okio.BufferedSource
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.util.system.ImageUtil
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.nio.ByteBuffer
import java.security.MessageDigest

/** What a page view is showing: the whole picture, what was left out of it, and how to show it again. */
class ShownImage(val pageId: Long, val original: ByteArray, val mask: PageMask?, val refresh: () -> Unit)

var View.shownImage: ShownImage?
    get() = getTag(R.id.tachiredo_shown_image) as? ShownImage
    set(value) = setTag(R.id.tachiredo_shown_image, value)

/** Every view under this one that shows a page. */
fun View.pageViews(): Sequence<View> = sequence {
    if (shownImage != null) yield(this@pageViews)
    if (this@pageViews is ViewGroup) {
        for (i in 0 until childCount) yieldAll(getChildAt(i).pageViews())
    }
}

object Erasing {

    val hider by lazy { ImageHider(HiddenImages(Injekt.get<Application>())) }

    val gesture by lazy { Injekt.get<PreferenceStore>().getBoolean("tachiredo_erase_gesture", true) }

    /** The same page of the same chapter gives the same id on every visit. */
    fun pageId(chapterUrl: String, index: Int): Long =
        ByteBuffer.wrap(MessageDigest.getInstance("MD5").digest("$chapterUrl#$index".toByteArray())).long

    /**
     * [source] without the images the reader has hidden, and what the view has to remember to hide more.
     * Animated pages are left alone, as is everything while the gesture is off and nothing is hidden.
     */
    suspend fun prepare(pageId: Long, source: BufferedSource, refresh: () -> Unit): Pair<BufferedSource, ShownImage?> {
        if (!gesture.get() && hider.store.rules.isEmpty()) return source to null
        if (ImageUtil.isAnimatedAndSupported(source)) return source to null
        val original = source.peek().readByteArray()
        val mask = hider.resolve(pageId, original) ?: return source to ShownImage(pageId, original, null, refresh)
        return Buffer().write(hider.apply(original, mask)) to ShownImage(pageId, original, mask, refresh)
    }
}

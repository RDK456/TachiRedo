package eu.kanade.tachiyomi.ui.reader.viewer.pager

import android.view.View
import androidx.viewpager.widget.ViewPager
import tachiyomi.core.common.preference.Preference

/** The page being turned swings off the spine, over the next one lying still beneath it. */
class PageFlip(private val rtl: Boolean, private val on: Preference<Boolean>) : ViewPager.PageTransformer {
    override fun transformPage(page: View, position: Float) {
        val flip = on.get() && position > -1f && position < 1f
        page.translationX = if (flip) -position * page.width else 0f
        // Right-to-left books are bound on the right, so there the other page is the one that turns
        val turned = if (rtl) position.coerceAtLeast(0f) else position.coerceAtMost(0f)
        page.pivotX = if (rtl) page.width.toFloat() else 0f
        page.pivotY = page.height / 2f
        page.cameraDistance = page.width * page.resources.displayMetrics.density * 3
        page.rotationY = if (flip) turned * 90f else 0f
    }
}
